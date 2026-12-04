import hmac
import json
import logging
import math
import os
import re
import sqlite3
from contextlib import asynccontextmanager
from pathlib import Path

import httpx
from fastapi import FastAPI, HTTPException, Request
from fastapi.responses import Response


logger = logging.getLogger("media-accounting")
database = Path("/data/accounting.sqlite")
job_pattern = re.compile(r"[A-Za-z0-9_-]{1,200}")
terminal_statuses = {"completed", "failed", "cancelled", "expired"}


@asynccontextmanager
async def lifespan(app):
    database.parent.mkdir(parents=True, exist_ok=True)
    with sqlite3.connect(database) as connection:
        connection.execute("CREATE TABLE IF NOT EXISTS billed_jobs (id TEXT PRIMARY KEY, cost REAL NOT NULL)")
        connection.execute("CREATE TABLE IF NOT EXISTS video_jobs (id TEXT PRIMARY KEY, model TEXT NOT NULL)")
    async with httpx.AsyncClient(timeout=180, follow_redirects=True) as client:
        app.state.client = client
        yield


app = FastAPI(lifespan=lifespan, docs_url=None, redoc_url=None)


def authorize(request):
    expected = "Bearer " + os.environ["LITELLM_MASTER_KEY"]
    if not hmac.compare_digest(request.headers.get("authorization", ""), expected):
        raise HTTPException(401, "Gateway authorization required")


def first_charge(job_id, cost):
    with sqlite3.connect(database, timeout=30) as connection:
        cursor = connection.execute("INSERT OR IGNORE INTO billed_jobs (id, cost) VALUES (?, ?)", (job_id, cost))
        return cost if cursor.rowcount == 1 else 0.0


@app.get("/health")
async def health():
    return {"status": "ok"}


async def relay(request, path, video=False):
    authorize(request)
    body = await request.body()
    if len(body) > 1024 * 1024:
        raise HTTPException(413, "Request too large")
    if path == "audio/speech":
        try:
            model = json.loads(body).get("model", "")
        except (ValueError, AttributeError):
            raise HTTPException(400, "Invalid speech request")
        if not isinstance(model, str) or not model.endswith(":free"):
            raise HTTPException(400, "This speech route accounts only for free models")
    headers = {"Authorization": "Bearer " + os.environ["LLM_PROVIDER_API_KEY"], "Content-Type": "application/json"}
    if "traceparent" in request.headers:
        headers["traceparent"] = request.headers["traceparent"]
    try:
        async with request.app.state.client.stream(request.method, "https://openrouter.ai/api/v1/" + path,
                                                   params=request.query_params, content=body, headers=headers) as upstream:
            content = bytearray()
            async for chunk in upstream.aiter_bytes():
                content.extend(chunk)
                if len(content) > 48 * 1024 * 1024:
                    raise HTTPException(413, "Generated media exceeds Telegram upload limit")
            cost = 0.0
            if video and upstream.headers.get("content-type", "").startswith("application/json"):
                result = json.loads(content)
                if isinstance(result, dict) and isinstance(result.get("id"), str):
                    with sqlite3.connect(database, timeout=30) as connection:
                        if request.method == "POST" and upstream.status_code < 300:
                            model = json.loads(body).get("model", "")
                            connection.execute("INSERT OR IGNORE INTO video_jobs (id, model) VALUES (?, ?)", (result["id"], model))
                        entry = connection.execute("SELECT model FROM video_jobs WHERE id = ?", (result["id"],)).fetchone()
                        if entry:
                            result.setdefault("model", entry[0])
                            content = json.dumps(result).encode()
                if isinstance(result, dict) and result.get("status") in terminal_statuses:
                    usage = result.get("usage") or {}
                    raw_cost = usage.get("cost")
                    job_id = result.get("id", "")
                    if raw_cost is None and result.get("status") == "completed":
                        logger.error(json.dumps({"event": "video.cost_missing", "job_id": job_id}))
                        raise HTTPException(502, "Provider did not report completed video cost")
                    if raw_cost is not None:
                        amount = float(raw_cost)
                        if not math.isfinite(amount) or amount < 0 or not job_pattern.fullmatch(job_id):
                            raise HTTPException(502, "Invalid provider billing data")
                        cost = first_charge(job_id, amount)
                        logger.info(json.dumps({"event": "video.cost_recorded", "job_id": job_id, "cost_usd": cost}))
            return Response(bytes(content), status_code=upstream.status_code, headers={
                "content-type": upstream.headers.get("content-type", "application/octet-stream"),
                "x-litellm-response-cost": str(cost), "x-litellm-total-tokens": "0"})
    except httpx.HTTPError:
        raise HTTPException(502, "Media provider connection failed")


@app.post("/audio/speech")
async def speech(request: Request):
    return await relay(request, "audio/speech")


@app.api_route("/videos", methods=["GET", "POST"])
async def videos(request: Request):
    return await relay(request, "videos", video=True)


@app.get("/videos/models")
async def video_models(request: Request):
    return await relay(request, "videos/models")


@app.get("/videos/{job_id}")
async def video_status(job_id: str, request: Request):
    if not job_pattern.fullmatch(job_id):
        raise HTTPException(400, "Invalid job id")
    return await relay(request, "videos/" + job_id, video=True)


@app.get("/videos/{job_id}/content")
async def video_content(job_id: str, request: Request):
    if not job_pattern.fullmatch(job_id):
        raise HTTPException(400, "Invalid job id")
    return await relay(request, "videos/" + job_id + "/content")
