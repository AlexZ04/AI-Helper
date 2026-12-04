import json
import urllib.request


base = "http://127.0.0.1:6006"


def graphql(query, variables=None):
    payload = json.dumps({"query": query, "variables": variables or {}}).encode()
    request = urllib.request.Request(base + "/graphql", data=payload, headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(request, timeout=30) as reply:
        result = json.load(reply)
    if result.get("errors"):
        raise RuntimeError("Phoenix retention configuration failed")
    return result["data"]


data = graphql("{ projects(first: 100) { edges { node { id name } } } projectTraceRetentionPolicies(first: 100) { edges { node { id name } } } }")
project = next((entry["node"] for entry in data["projects"]["edges"] if entry["node"]["name"] == "ai-helper"), None)
if project is None:
    request = urllib.request.Request(base + "/v1/projects", data=json.dumps({"name": "ai-helper"}).encode(),
                                     headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(request, timeout=30):
        pass
    projects = graphql("{ projects(first: 100) { edges { node { id name } } } }")
    project = next(entry["node"] for entry in projects["projects"]["edges"] if entry["node"]["name"] == "ai-helper")

policy = next((entry["node"] for entry in data["projectTraceRetentionPolicies"]["edges"]
               if entry["node"]["name"] == "ai-helper-7-days"), None)
settings = {"name": "ai-helper-7-days", "cronExpression": "0 0 * * *", "rule": {"maxDays": {"maxDays": 7}},
            "addProjects": [project["id"]]}
if policy:
    settings["id"] = policy["id"]
    graphql("mutation($input: PatchProjectTraceRetentionPolicyInput!) { patchProjectTraceRetentionPolicy(input: $input) { node { id } } }",
            {"input": settings})
else:
    graphql("mutation($input: CreateProjectTraceRetentionPolicyInput!) { createProjectTraceRetentionPolicy(input: $input) { node { id } } }",
            {"input": settings})
print("Phoenix: seven-day retention configured for ai-helper, cleanup runs daily.")
