.env:
	@cp .env.example .env;

.PHONY: up
up: .env
	@podman compose up --build;

.PHONY: infra
infra: .env
	@podman compose up postgres pgadmin keycloak mailpit;

.PHONY: down
down: .env
	@podman compose down --volumes;

.PHONY: init_server
init_server:
	@podman run --rm -it -v ./server:/workspace:rw,Z -w /workspace -u 1000:1000 --userns=keep-id \
		docker.io/library/gradle:9.8.2-jdk25 gradle init;
