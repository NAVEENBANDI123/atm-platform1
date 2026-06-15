.PHONY: help up down logs build ps backend-test frontend-build clean \
        prod-pull prod-up prod-down prod-logs scan

COMPOSE      ?= docker compose
PROD_COMPOSE ?= docker compose -f docker-compose.prod.yml --env-file .env.prod

help: ## Show this help
	@grep -E '^[a-zA-Z_-]+:.*?## .*$$' $(MAKEFILE_LIST) | awk 'BEGIN {FS = ":.*?## "}; {printf "  \033[36m%-16s\033[0m %s\n", $$1, $$2}'

# ---------------------------------------------------------------------
# Local development (builds images from source)
# ---------------------------------------------------------------------
up: ## Start the full dev stack (db + api + web) with Docker Compose
	$(COMPOSE) up --build

down: ## Stop and remove dev containers
	$(COMPOSE) down

logs: ## Tail logs from all dev services
	$(COMPOSE) logs -f

build: ## Build all Docker images
	$(COMPOSE) build

ps: ## Show running containers
	$(COMPOSE) ps

backend-test: ## Run backend unit tests
	cd backend && mvn -B verify

frontend-build: ## Lint and build the frontend
	cd frontend && npm ci && npm run lint && npm run build

clean: ## Remove build artifacts
	cd backend && mvn -q clean || true
	rm -rf frontend/dist frontend/node_modules

# ---------------------------------------------------------------------
# Production (runs pre-built images from GHCR; needs .env.prod)
# ---------------------------------------------------------------------
prod-pull: ## Pull the published prod images defined in .env.prod
	$(PROD_COMPOSE) pull

prod-up: ## Start the prod stack in the background
	$(PROD_COMPOSE) up -d

prod-down: ## Stop the prod stack
	$(PROD_COMPOSE) down

prod-logs: ## Tail logs from the prod stack
	$(PROD_COMPOSE) logs -f

# ---------------------------------------------------------------------
# Security
# ---------------------------------------------------------------------
scan: ## Scan locally-built images for HIGH/CRITICAL vulns (needs Trivy)
	$(COMPOSE) build
	trivy image --severity HIGH,CRITICAL --ignore-unfixed atm-platform1-backend:latest || true
	trivy image --severity HIGH,CRITICAL --ignore-unfixed atm-platform1-frontend:latest || true
