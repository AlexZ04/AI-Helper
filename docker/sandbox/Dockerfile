FROM debian:bookworm-slim

RUN apt-get update \
    && apt-get install -y --no-install-recommends \
        bash \
        coreutils \
        findutils \
        grep \
        sed \
        gawk \
        tar \
        gzip \
        xz-utils \
        bzip2 \
        diffutils \
        file \
        jq \
        less \
        python3 \
        python3-minimal \
        ca-certificates \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --gid 10001 shellbox \
    && useradd --uid 10001 --gid shellbox --no-create-home --shell /bin/bash shellbox \
    && mkdir -p /workspace \
    && chown 10001:10001 /workspace

COPY run-command.py /usr/local/bin/sandbox-run.py

WORKDIR /workspace
USER 10001:10001

CMD ["sleep", "infinity"]