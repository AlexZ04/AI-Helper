import base64
import json
import os
import re

import httpx
from litellm import CustomLLM
from litellm.llms.custom_llm import CustomLLMError
from litellm.types.utils import Choices, Message, Usage


class MediaGateway(CustomLLM):
    async def acompletion(self, model, messages, api_base, custom_prompt_dict, model_response,
                          print_verbose, encoding, api_key, logging_obj, optional_params, **kwargs):
        try:
            command = json.loads(messages[-1]["content"])
            operation = command["operation"]
            if model == "speech" and operation == "speech":
                method, path = "POST", "/audio/speech"
            elif model == "video" and operation == "create_video":
                method, path = "POST", "/videos"
            elif model == "video" and operation == "video_models":
                method, path = "GET", "/videos/models"
            elif model == "video" and operation in {"get_video", "download_video"}:
                job_id = command.get("id", "")
                if not re.fullmatch(r"[A-Za-z0-9_-]{1,200}", job_id):
                    raise ValueError("Invalid video job id")
                method, path = "GET", "/videos/" + job_id
                if operation == "download_video":
                    path += "/content"
            else:
                raise ValueError("Unsupported media operation")
        except (ValueError, KeyError, TypeError, IndexError):
            raise CustomLLMError(status_code=400, message="Invalid media gateway request")

        headers = {"Authorization": "Bearer " + os.environ["LITELLM_MASTER_KEY"]}
        try:
            async with httpx.AsyncClient(timeout=180) as client:
                response = await client.request(method, "http://media-adapter:8080" + path,
                                                headers=headers, json=command.get("body") if method == "POST" else None)
        except httpx.HTTPError:
            raise CustomLLMError(status_code=502, message="Media gateway unavailable")
        if response.status_code >= 400:
            raise CustomLLMError(status_code=response.status_code, message="Media provider rejected request")
        if operation in {"speech", "download_video"}:
            result = {"data": base64.b64encode(response.content).decode()}
        else:
            result = response.json()
        model_response.choices = [Choices(index=0, finish_reason="stop", message=Message(role="assistant", content=json.dumps(result)))]
        model_response.model = result.get("model", command.get("body", {}).get("model", "media/" + model))
        model_response.usage = Usage(prompt_tokens=0, completion_tokens=0, total_tokens=0)
        model_response._hidden_params["response_cost"] = float(response.headers.get("x-litellm-response-cost", "0"))
        return model_response


media_gateway = MediaGateway()
