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

O banco H2 é criado em `backend-java/data/`. Console: http://localhost:8080/h2-console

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
