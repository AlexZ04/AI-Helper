FROM python:3.13.18-slim-trixie

RUN groupadd --gid 10001 sandbox \
    && useradd --uid 10001 --gid sandbox --no-create-home sandbox \
    && mkdir /workspace

WORKDIR /workspace
USER 10001:10001
CMD ["sleep", "infinity"]
