# Ledgerjobes · Leitor de Notas Fiscais Transjobes

Sistema para upload, leitura, validação e gestão de notas fiscais (NF-e).

- **Backend:** Java 17 + Spring Boot 3 (MVC, Spring Data JPA, H2)
- **Frontend:** React 18 + Vite + CSS puro

## Funcionalidades

- Upload por arrastar-e-soltar de **XML**, **PDF** e **imagens** (até 15 MB)
- Leitura automática do XML da NF-e: chave de acesso, CNPJ, fornecedor, data de emissão, valor total e itens
- Leitura simulada (OCR mock) de PDF: localiza a chave de acesso e deriva o CNPJ e o mês/ano de emissão
- Validações fiscais no backend e, em tempo real, no frontend:
  - dígito verificador **Módulo 11** da chave de 44 dígitos
  - CNPJ com 14 dígitos
  - quantidade × valor unitário = total do item
  - soma dos itens = valor total da nota (`BigDecimal`)
- Status: Pendente, Aprovada, Em Revisão, Duplicada e Falha
- CRUD completo: cadastrar, editar, pesquisar (chave, CNPJ ou fornecedor), filtrar por status, paginar, visualizar e excluir (com confirmação)

## Estrutura

```
backend-java/     API REST Spring Boot
frontend-react/   Interface React (Vite)
exemplos/         XML de NF-e fictícia para testes
```

## Como rodar

### Backend (porta 8080)

Requer Java 17+ e Maven.

```bash
cd backend-java
mvn spring-boot:run
```

O banco H2 é criado em `backend-java/data/`. Para abrir o console web do banco, rode com `H2_CONSOLE=true` e acesse http://localhost:8080/h2-console

### Frontend (porta 5173)

Requer Node.js 18+.

```bash
cd frontend-react
npm install
npm run dev
```

Acesse http://localhost:5173. As chamadas a `/api` são repassadas ao backend pelo proxy do Vite.

**Portas diferentes:** se o backend estiver em outra porta, defina `BACKEND_URL` antes de iniciar o frontend:

```bash
# PowerShell
$env:BACKEND_URL="http://localhost:8081"; npm run dev
# Bash
BACKEND_URL=http://localhost:8081 npm run dev
```

Nesse caso, ajuste também `server.port` em `backend-java/src/main/resources/application.properties` ou rode `mvn spring-boot:run -Dspring-boot.run.arguments=--server.port=8081`.

## API REST

| Método | Rota | Descrição |
|---|---|---|
| `POST` | `/api/notas/upload` | Lê um arquivo (multipart, campo `arquivo`) e devolve a nota extraída, sem salvar |
| `POST` | `/api/notas` | Valida e salva uma nota |
| `PUT` | `/api/notas/{id}` | Valida e atualiza uma nota |
| `GET` | `/api/notas` · `/api/notas/pesquisa` | Pesquisa paginada (`termo`, `status`, `pagina`, `tamanho`) |
| `GET` | `/api/notas/{id}` | Detalhes de uma nota |
| `GET` | `/api/notas/resumo` | Totais para os cards do painel |
| `DELETE` | `/api/notas/{id}` | Exclui uma nota |

## Teste rápido

Com os dois servidores rodando, arraste `exemplos/nfe-exemplo.xml` para a área de upload. A nota aparece como **Pendente**, com 2 itens. Clique em **Salvar nota** e ela passa a **Aprovada**. Enviar o mesmo arquivo de novo mostra **Duplicada**.

## Publicação (deploy)

A Vercel hospeda só o **frontend** (arquivos estáticos). O **backend** Spring Boot precisa de um serviço que rode Java, como o [Render](https://render.com) ou o [Railway](https://railway.app). O `backend-java/Dockerfile` serve para os dois.

### 1. Backend (exemplo no Render)

1. **New → Web Service**, conecte o repositório do GitHub.
2. **Root Directory:** `backend-java` · **Runtime/Language:** Docker.
3. Em **Environment**, adicione `CORS_ALLOWED_ORIGINS` = `https://ledgerjobes.vercel.app` (o endereço do frontend; vários separados por vírgula).
4. Crie o serviço e anote a URL gerada, ex.: `https://ledgerjobes-api.onrender.com`.

### 2. Frontend (Vercel)

1. Em **Settings → Environment Variables**, adicione `VITE_API_URL` = `https://ledgerjobes-api.onrender.com/api`.
2. Faça um **Redeploy**: a variável só é aplicada num build novo.

### Variáveis de ambiente

| Variável | Onde | Padrão | Para quê |
|---|---|---|---|
| `PORT` | backend | `8080` | Porta HTTP (definida automaticamente pelo serviço de hospedagem) |
| `CORS_ALLOWED_ORIGINS` | backend | `http://localhost:*,http://127.0.0.1:*` | Endereços do frontend autorizados a chamar a API |
| `H2_CONSOLE` | backend | `false` | `true` liga o console web do banco (só para uso local) |
| `VITE_API_URL` | frontend | `/api` | Endereço da API usado pelo navegador |
| `BACKEND_URL` | frontend (dev) | `http://localhost:8080` | Destino do proxy do Vite em desenvolvimento |

> **Atenção:** o banco H2 grava em arquivo dentro do container. Nos planos gratuitos o disco é apagado a cada reinício ou deploy, e as notas se perdem. Para uso real, use um disco persistente ou troque para PostgreSQL.
