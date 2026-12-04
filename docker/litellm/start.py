import os
import sys
from urllib.parse import quote

user = quote(os.environ["POSTGRES_USER"], safe="")
password = quote(os.environ["POSTGRES_PASSWORD"], safe="")
os.environ["DATABASE_URL"] = f"postgresql://{user}:{password}@postgres:5432/ai_helper_gateway"
os.execvp("litellm", ["litellm", *sys.argv[1:]])
