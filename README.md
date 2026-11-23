# AI-Helper

Java-приложение запускается локально на JDK 21. Docker Compose поднимает PostgreSQL с pgvector, LiteLLM Proxy и Sandbox. Для доступа к локальным портам используйте Docker Engine 28+ с Linux-контейнерами и Docker Compose v2.

## Настройка и запуск

1. Откройте `.env` в корне проекта. Если файла ещё нет, скопируйте `.env.example` (PowerShell: `Copy-Item .env.example .env`, Bash: `cp .env.example .env`). Для локальной разработки PostgreSQL использует `postgres` как имя пользователя и пароль. Заполните `LITELLM_MASTER_KEY` случайным значением с префиксом `sk-`. Используйте значения в одну строку без кавычек, пробелов, обратных слешей и `$`.
2. Из корня проекта запустите инфраструктуру:

   ```sh
   docker compose --env-file .env -f docker/docker-compose.yml up -d --build --wait
   ```

3. В IntelliJ IDEA импортируйте проект Gradle, выберите JDK 21 и запустите или отладьте `ru.hits.ai.AiHelperApplication`. Рабочий каталог конфигурации запуска должен быть корнем проекта. Spring Boot прочитает `.env` автоматически. В `http://localhost:8080/actuator/health` компоненты `db` и `liteLlm` должны иметь статус `UP`.

| Сервис | Доступ |
| --- | --- |
| PostgreSQL | `127.0.0.1:15432`, база `ai_helper` |
| LiteLLM Proxy | `http://127.0.0.1:4000`, авторизация `Bearer` с `LITELLM_MASTER_KEY` |
| Sandbox | Через `docker compose exec`, HTTP API будет добавлен позже |

В LiteLLM список `model_list` пока пуст. `LLM_PROVIDER_API_KEY` можно оставить пустым до подключения провайдера. При настройке модели в `docker/litellm/config.yaml` укажите `api_key: os.environ/LLM_PROVIDER_API_KEY`, если выбранный провайдер использует API-ключ.

Sandbox работает без Docker-сети от непривилегированного пользователя. Контейнер имеет ограничения CPU и RAM, а `/workspace` размещён в tmpfs. Healthcheck проверяет доступность рабочего каталога для записи.

## Проверка и остановка

```sh
docker compose --env-file .env -f docker/docker-compose.yml ps
docker compose --env-file .env -f docker/docker-compose.yml exec postgres psql -U postgres -d ai_helper -c "SELECT '[1,2]'::vector;"
docker compose --env-file .env -f docker/docker-compose.yml exec sandbox id
docker compose --env-file .env -f docker/docker-compose.yml down
```

Остановка через `down` сохраняет именованный том `postgres_local_data`. Скрипт `docker/postgres/init.sql` выполняется при создании нового хранилища. Старый том `postgres_data` можно использовать для доступа к ранее сохранённым данным со старыми реквизитами. Смена `POSTGRES_USER` и `POSTGRES_PASSWORD` в `.env` сама по себе не меняет роли в существующем томе.
