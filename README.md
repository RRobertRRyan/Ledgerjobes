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
- CRUD completo: cadastrar, editar, pesquisar (chave, CNPJ ou fornecedor), filtrar por status e período, paginar, visualizar e excluir (com confirmação)
- **Guarda imutável do arquivo original:** todo XML/PDF/imagem enviado é gravado em `backend-java/guarda-originais/<tenant>/`, somente leitura e identificado pelo SHA-256. Excluir uma nota não apaga o original
- **Exportação para Excel (.xlsx)** com os filtros da tabela, gerada em streaming (Apache POI `SXSSFWorkbook`):
  - `Resumo_Notas`: chave, CNPJ, razão social, emissão, valor, status, evento fiscal (SEFAZ), Job/OS, erros, se tem XML original e hash SHA-256
  - `Itens_Notas` (opcional): itens ligados por `ID Nota` e chave de acesso
  - `Auditoria_Exportacao`: filtros, data/hora, totais e aviso de que o Excel não substitui o XML fiscal
  - chave, CNPJ e hash como texto; valores como número; datas como data; textos protegidos contra *formula injection*
- **Isolamento por empresa (tenant), perfil e auditoria:** todas as consultas filtram por `tenant_id`; exportar exige perfil `ADMIN` ou `FINANCEIRO`; cada exportação (ou tentativa negada) gera um log `AUDITORIA` com tenant, usuário, filtros, quantidade e horário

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
| `DELETE` | `/api/notas/{id}` | Exclui uma nota (o arquivo original continua guardado) |
| `GET` | `/api/notas/exportar` | Baixa o .xlsx (`busca`, `status`, `dataInicio`, `dataFim`, `incluirItens`). Respostas: 200 arquivo · 204 nada encontrado · 400 filtro inválido · 403 perfil sem permissão · 413 acima do limite |

### Contexto da requisição (tenant, usuário e perfil)

Toda rota lê os cabeçalhos `X-Tenant-Id`, `X-Usuario-Id` e `X-Perfil`. Sem eles, valem `TENANT_PADRAO` e `PERFIL_PADRAO`. O frontend envia os valores de `VITE_TENANT_ID`, `VITE_USUARIO_ID` e `VITE_PERFIL`.

> ⚠️ **Ainda não há autenticação.** Esses cabeçalhos são enviados pelo próprio cliente e podem ser alterados por quem chama a API. Eles já organizam o isolamento por empresa e a regra de permissão, mas só viram proteção real quando forem preenchidos a partir de um login (ex.: Spring Security + JWT), trocando apenas a classe `ContextoUsuarioResolver`.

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
| `TENANT_PADRAO` | backend | `transjobes` | Tenant usado quando não vem o cabeçalho `X-Tenant-Id` |
| `PERFIL_PADRAO` | backend | `OPERADOR` | Perfil usado quando não vem o cabeçalho `X-Perfil` |
| `GUARDA_DIRETORIO` | backend | `./guarda-originais` | Pasta da guarda imutável dos arquivos originais |
| `EXPORTACAO_LIMITE_LINHAS` | backend | `50000` | Máximo de notas por exportação (acima disso: 413) |
| `EXPORTACAO_PERFIS` | backend | `ADMIN,FINANCEIRO` | Perfis que podem exportar (os demais recebem 403) |
| `VITE_TENANT_ID` / `VITE_USUARIO_ID` / `VITE_PERFIL` | frontend | `transjobes` / `usuario-local` / `FINANCEIRO` | Contexto enviado nos cabeçalhos |
| `VITE_API_URL` | frontend | `/api` | Endereço da API usado pelo navegador |
| `BACKEND_URL` | frontend (dev) | `http://localhost:8080` | Destino do proxy do Vite em desenvolvimento |

> **Atenção:** o banco H2 e a guarda de originais gravam em disco dentro do container. Nos planos gratuitos o disco é apagado a cada reinício ou deploy, e as notas se perdem. Para uso real, use um disco persistente ou troque para PostgreSQL.
