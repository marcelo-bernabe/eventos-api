# Eventos API — Sistema de Gestión de Reservas de Eventos con Tickets

CDY2204 Desarrollo Cloud Native · Semana 3: *Construyendo y desplegando una solución Cloud Native* · Semana 6: *gestión de usuario y componentes* ([ver sección Semana 6](#semana-6--api-gateway--azure-ad)) · Semana 8: *sistema asíncrono con colas* ([ver sección Semana 8](#semana-8--colas-rabbitmq--roles))

Microservicio Spring Boot que gestiona eventos, reservas y **tickets personalizados**:

- Los tickets (PDF) se **generan y almacenan temporalmente en Amazon EFS**, montado en la EC2 y compartido con el contenedor.
- Se **suben automáticamente a Amazon S3** con la estructura `evento{id}/{usuario}/ticket{NNN}.pdf`.
- Se pueden subir, descargar (por ticket, usuario o evento), modificar y eliminar, y se consulta su **historial con filtros**.
- Se reportan **estadísticas de ventas y reservas por evento**.
- **CI/CD:** cada push a `main` compila, ejecuta tests, publica la imagen en **Docker Hub** y la despliega en **EC2** con **GitHub Actions**.

## Arquitectura

```
                 push a main
 Desarrollador ─────────────► GitHub Actions ──(build + test)──► Docker Hub
                                    │                               │ docker pull
                                    └──────── SSH ────────► EC2 (Amazon Linux 2023)
                                                            │  contenedor eventos-api :8080
 Postman ──── HTTP :8080 ─────────────────────────────────► │   ├─ /app/efs  ◄── EFS (/mnt/efs/tickets, NFS 2049)
                                                            │   ├─ S3 (rol LabInstanceProfile)
                                                            │   └─ Oracle Autonomous DB (wallet)
```

Flujo de un ticket:

```
POST /api/tickets ──► PDF en EFS: /mnt/efs/tickets/evento1/juan.perez_mail.com/ticket001.pdf   (estado GENERADO)
                  └─► subida automática a S3: s3://bucket/evento1/juan.perez_mail.com/ticket001.pdf (estado SUBIDO_S3)
PUT    /api/tickets/{id} ──► regenera el PDF en EFS y reemplaza el objeto en S3 (versionArchivo + 1)
DELETE /api/tickets/{id} ──► borra de S3 y EFS; el registro queda en el historial (estado ELIMINADO)
```

El usuario se deriva del email del cliente (`juan.perez@mail.com` → `juan.perez_mail.com`) para que sea un nombre de carpeta válido. Los filtros `usuario=` aceptan el email o el nombre de carpeta.

## Semana 6 · API Gateway + Azure AD

```
Postman ──(1) client credentials──► Azure AD (Entra ID) ──► token JWT
   │
   └──(2) Authorization: Bearer <JWT>──► AWS API Gateway (HTTP API)
                                          │ autorizador JWT: valida emisor (tenant) y audiencia (app)
                                          │ sin token / token inválido → 401 (no llega al backend)
                                          └──► EC2 :8080  Spring Boot + Spring Security
                                                 valida firma, expiración, emisor y audiencia otra vez
```

- **Spring Security** ([SecurityConfig.java](src/main/java/cl/duoc/eventos/config/SecurityConfig.java)): todos los endpoints exigen un JWT de Azure AD. Solo `/actuator/health` es público (lo usa el pipeline). Opcionalmente exige un App Role (`AZURE_ROL_REQUERIDO`).
- **API Gateway**: [apigateway/eventos-api-gateway.openapi.json](apigateway/eventos-api-gateway.openapi.json) registra las 28 rutas del backend con un autorizador JWT de Azure AD.
- **Docker**: `docker compose up --build` para desarrollo local ([docker-compose.yml](docker-compose.yml)); en la nube, la misma imagen se despliega en EC2 con el pipeline.
- **Postman**: [postman/CDY2204-semana6-apigateway-azuread.postman_collection.json](postman/CDY2204-semana6-apigateway-azuread.postman_collection.json).

### 1. Azure AD (Microsoft Entra ID)

1. portal.azure.com → **Microsoft Entra ID** → *Overview*: copia el **Tenant ID**.
2. **App registrations → New registration**: nombre `eventos-api`, *Accounts in this organizational directory only*, sin Redirect URI → **Register**. Copia el **Application (client) ID**.
3. **Expose an API → Application ID URI → Add**: acepta `api://<client-id>` → **Save**.
4. **Manifest**: cambia `"requestedAccessTokenVersion"` (dentro de `"api"`) de `null` a `2` → **Save**. En el formato antiguo del manifest la propiedad se llama `"accessTokenAcceptedVersion"`, en la raíz. Así el token es v2.0 y su emisor es `https://login.microsoftonline.com/<tenant>/v2.0`, el que espera el API Gateway.
5. **Certificates & secrets → New client secret** → copia el **Value** (solo se muestra una vez).
6. *(Opcional, autorización por rol)* **App roles → Create app role**: *Display name* `Gestion de tickets`, *Allowed member types* **Applications**, *Value* `Tickets.Gestion`. Luego **API permissions → Add a permission → My APIs → eventos-api → Application permissions → Tickets.Gestion → Add** → **Grant admin consent**. Requiere ser administrador del tenant.

### 2. Backend en la EC2

Agrega a `~/eventos.env` en la EC2 (antes del push, o la app no arranca):

```
AZURE_TENANT_ID=<tenant-id>
AZURE_CLIENT_ID=<client-id>
# AZURE_ROL_REQUERIDO=Tickets.Gestion   (solo si hiciste el paso 6)
```

Haz push a `main`: el pipeline despliega la versión securitizada.

### 3. AWS API Gateway (HTTP API)

1. En [apigateway/eventos-api-gateway.openapi.json](apigateway/eventos-api-gateway.openapi.json) reemplaza `REEMPLAZAR_IP_EC2`, `REEMPLAZAR_TENANT_ID` y `REEMPLAZAR_CLIENT_ID` (VS Code: `Ctrl+H` → *Replace All*).
2. Consola → **API Gateway → Create API → HTTP API → Import** → sube el archivo → **Import**.
3. Revisa:
   - **Routes**: las 28 rutas, cada una con el autorizador `azure-ad-jwt` (excepto `/actuator/health`).
   - **Authorization**: autorizador **JWT** con *Issuer* `https://login.microsoftonline.com/<tenant>/v2.0` y *Audience* `<client-id>`.
   - **Integrations**: HTTP URI `http://<IP-EC2>:8080` con el mapeo `overwrite:path = $request.path`.
4. **Stages**: si no existe, crea el stage `$default` con *Enable automatic deployment*.
5. Copia la **Invoke URL** (`https://xxxx.execute-api.us-east-1.amazonaws.com`).

> Si la IP de la EC2 cambia al reiniciar el lab, edita la integración (o reimporta el archivo con *Overwrite*). Para evitarlo, asigna una **Elastic IP** a la EC2.

### 4. Postman

Importa la colección de la semana 6 y completa sus variables: `gatewayUrl`, `ec2Url`, `tenantId`, `clientId` y `clientSecret` (no guardes el secret en el repositorio). Ejecuta en orden:

| # | Petición | Resultado esperado |
|---|---|---|
| 0 | Obtener token de Azure AD | 200 con `access_token` (se guarda solo). Puedes decodificarlo en [jwt.ms](https://jwt.ms) |
| 1 | Sin token | **401** del API Gateway |
| 2–8 | Reserva, generar, subir a S3, modificar, descargar, eliminar, estadísticas | 200/201 a través del API Gateway con el token |
| 9 | Directo a la EC2 sin token | **401** de Spring Security |
| 10 | Token falso | **401** |

## Semana 8 · Colas RabbitMQ + roles

```
             (rol Tickets.Admin)                                   ┌──────────── EC2 (red Docker eventos-net) ────────────┐
Postman ──► API Gateway (JWT Azure AD) ──► Spring Boot ── productor ──► RabbitMQ  cola 1: tickets.cola1               │
                                           │                   │         (contenedor) cola 2: tickets.cola2.errores      │
                                           │                   └── si falla la publicación ──► cola 2                    │
                                           └── POST /api/cola/procesar (consumidor) ◄── cola 1                            │
                                                  ├─ mensaje válido ──► tabla TICKET_REGISTRO_COLA                       │
                                                  └─ mensaje inválido ──► cola 2 (con el motivo del error)               │
                                                                                     └──────────────────────────────────────┘
```

- **Productor** ([TicketColaProducer.java](src/main/java/cl/duoc/eventos/service/TicketColaProducer.java)): cada operación sobre un ticket (`GENERADO`, `SUBIDO_S3`, `MODIFICADO`, `ELIMINADO`) se publica en la **cola 1**. Si la publicación falla, el ticket se envía a la **cola 2**.
- **Consumidor** ([ColaService.java](src/main/java/cl/duoc/eventos/service/ColaService.java)): el endpoint adicional `POST /api/cola/procesar` lee la cola 1 y guarda cada mensaje en la tabla **`TICKET_REGISTRO_COLA`** (distinta a las de las sumativas anteriores). Los mensajes que no se pueden leer, validar o guardar van a la cola 2 con el motivo del error.
- **Colas** ([RabbitConfig.java](src/main/java/cl/duoc/eventos/config/RabbitConfig.java)): exchange `tickets.exchange`; la cola 1 tiene la cola 2 como *dead-letter*.
- **RabbitMQ en Docker**: el pipeline lo levanta en la EC2 (`rabbitmq:3.13-management`) en la misma red que la app. Localmente: `docker compose up --build`.
- **2 roles** ([SecurityConfig.java](src/main/java/cl/duoc/eventos/config/SecurityConfig.java)): `Tickets.Descarga` solo puede usar `GET /api/tickets/descargar` y `GET /api/tickets/{id}/descargar`; `Tickets.Admin` puede usar el resto de los endpoints. Rol incorrecto → **403**.

| Endpoint (rol Admin) | Descripción |
|---|---|
| `GET /api/cola/estado` | Mensajes pendientes en la cola 1 y la cola 2 |
| `POST /api/cola/procesar?max=100` | **Endpoint adicional**: consume la cola 1 y guarda en la BD; los fallidos van a la cola 2 |
| `GET /api/cola/registros` | Registros guardados en `TICKET_REGISTRO_COLA` |
| `GET /api/cola/errores` | Mensajes de la cola 2 (se muestran sin quitarlos) |
| `POST /api/cola/mensajes` | Publica un mensaje manual en la cola 1 (para probar el manejo de errores) |

> **Azure AD B2C**: el tenant `cloudNative003b4.onmicrosoft.com` es un tenant de Azure AD B2C. En B2C el portal no muestra la opción *App roles*, por lo que los 2 roles se definen en el **Manifiesto** de la app `eventos-api` (propiedad `appRoles`) y se asignan a las apps cliente como *permisos de aplicación* con consentimiento de administrador.

### 1. Roles en Azure AD

En la app **`eventos-api`** (la API):

1. **Manifiesto** → reemplaza `"appRoles": [],` por los dos roles (cada uno con un `id` GUID único y `allowedMemberTypes: ["Application"]`) → **Guardar**:

   | Display name | Allowed member types | Value | Description |
   |---|---|---|---|
   | `Administrador de tickets` | Applications | `Tickets.Admin` | Todos los endpoints excepto descargar tickets |
   | `Descarga de tickets` | Applications | `Tickets.Descarga` | Solo descargar tickets |

Crea **dos apps cliente** (una por rol), cada una con **App registrations → New registration** (single tenant):

2. `eventos-cliente-admin` y `eventos-cliente-descarga`. Copia el **Application (client) ID** de cada una.
3. En cada una: **Certificates & secrets → New client secret** → copia el **Value**.
4. En cada una: **API permissions → Add a permission → My APIs → eventos-api → Application permissions** → marca **solo su rol** (`Tickets.Admin` o `Tickets.Descarga`) → **Add permissions** → **Grant admin consent** → *Yes*.

El token de cada cliente trae el claim `"roles": ["Tickets.Admin"]` o `"roles": ["Tickets.Descarga"]` (compruébalo en [jwt.ms](https://jwt.ms)).

### 2. EC2

1. Security group `sg-eventos-ec2` → regla de entrada **TCP 15672** desde *My IP* (consola de RabbitMQ).
2. Si la instancia es `t2.micro` (1 GB) y la app y RabbitMQ no caben en memoria, agrega swap:
   ```bash
   sudo dd if=/dev/zero of=/swapfile bs=1M count=1024 && sudo chmod 600 /swapfile
   sudo mkswap /swapfile && sudo swapon /swapfile
   echo '/swapfile swap swap defaults 0 0' | sudo tee -a /etc/fstab
   ```
3. Haz push a `main`. El pipeline crea la red `eventos-net`, levanta RabbitMQ, genera sus credenciales en `~/eventos.env` (`RABBITMQ_DEFAULT_USER` / `RABBITMQ_DEFAULT_PASS`) y despliega la app.
4. Consola de RabbitMQ: `http://<IP-EC2>:15672` (usuario y clave: `grep RABBITMQ ~/eventos.env` en la EC2) → **Queues**: `tickets.cola1` y `tickets.cola2.errores`.

> **Oracle Cloud**: la tabla `TICKET_REGISTRO_COLA` se crea sola en la base configurada. Para usar Oracle Autonomous Database en vez de H2, copia el wallet a `~/wallet` en la EC2 y, en `~/eventos.env`, reemplaza `SPRING_PROFILES_ACTIVE=h2` por `DB_TNS_NAME`, `DB_USERNAME`, `DB_PASSWORD` y `TNS_ADMIN=/app/wallet`.

### 3. API Gateway

Se agregaron 5 rutas (`/api/cola/...`, 33 en total). En la API → **Volver a importar** (*Reimport*) → sube [apigateway/eventos-api-gateway.openapi.json](apigateway/eventos-api-gateway.openapi.json). El autorizador JWT valida el token; los roles los verifica Spring Security (el autorizador JWT de HTTP API solo evalúa scopes, no el claim `roles`).

### 4. Postman

Importa [postman/CDY2204-semana8-colas-roles.postman_collection.json](postman/CDY2204-semana8-colas-roles.postman_collection.json), completa `gatewayUrl`, `clientIdAdmin`, `clientSecretAdmin`, `clientIdDescarga` y `clientSecretDescarga`, y ejecuta las carpetas en orden:

| Carpeta | Qué demuestra |
|---|---|
| 1. Autenticación | Un token por rol (Admin y Descarga) |
| 2. Seguridad y roles | Sin token → 401; rol Descarga en endpoint de Admin → 403; rol Admin en descarga → 403 |
| 3. Tickets (Admin) | Los 5 endpoints del caso; cada operación se publica en la cola 1 |
| 4. Descarga (Descarga) | Descargar tickets por evento y por usuario |
| 5. Colas | Estado → procesar cola 1 → registros en BD → mensaje inválido → cola 2 |

## Tecnologías

Java 17 · Spring Boot 3.3 (Web, Validation, Data JPA, Actuator, Security + OAuth2 Resource Server, AMQP) · RabbitMQ · Azure AD (Entra ID) · AWS API Gateway · Oracle Autonomous Database · AWS SDK v2 (S3) · Amazon EFS · OpenPDF · Docker · GitHub Actions · EC2

## Estructura

```
src/main/java/cl/duoc/eventos
├── controller   EventoController, CompraController, TicketController, ResumenController
├── service      TicketService, TicketPdfService, EfsStorageService, S3StorageService,
│                EstadisticaService, EventoService, CompraService, ResumenPdfService
├── model        Evento, Compra, Ticket, EstadoTicket
├── repository   EventoRepository, CompraRepository, TicketRepository
├── dto          Requests y responses
├── config       S3Config, DataInitializer
└── exception    Manejo global de errores (400, 404, 409, 500, 502)
.github/workflows/deploy.yml   Pipeline CI/CD
scripts/setup-ec2.sh           Prepara la EC2 (Docker + montaje de EFS)
postman/                       Colección de pruebas (semanas 1, 2 y 3)
```

## Endpoints

### Tickets (semana 3)

| Método | Ruta | Requisito | Descripción |
|---|---|---|---|
| POST | `/api/tickets` | Generar tickets | Body `{"numeroResumen": 1, "zona": "VIP"}`. Genera un ticket por entrada en EFS y lo **sube automáticamente a S3**. `?subirS3=false` lo deja solo en EFS. Si la reserva ya tiene tickets → 409 |
| POST | `/api/tickets/{id}/s3` | Subir a S3 | Sube a S3 un ticket que está solo en EFS. Si ya está → 409 |
| POST | `/api/tickets/s3?eventoId=&usuario=` | Subir a S3 | Sube todos los tickets pendientes del filtro |
| GET | `/api/tickets/{id}/descargar` | Descargar | Descarga un ticket (PDF) desde S3 |
| GET | `/api/tickets/descargar?eventoId=&usuario=` | Descargar por usuario o evento | ZIP con los tickets desde S3 |
| PUT | `/api/tickets/{id}` | Modificar | Body `{"nombreTitular": "...", "zona": "...", "asiento": "..."}`. Regenera en EFS y reemplaza en S3 |
| DELETE | `/api/tickets/{id}` | Eliminar | Borra de S3 y EFS; queda como ELIMINADO en el historial. Repetirlo → 404 |
| GET | `/api/tickets/historial?eventoId=&usuario=&estado=&numeroResumen=&desde=&hasta=` | Historial | Historial de archivos generados con filtros (fechas `yyyy-MM-dd`, estado `GENERADO`/`SUBIDO_S3`/`ELIMINADO`) |
| GET | `/api/tickets/{id}` | | Detalle del ticket |
| GET | `/api/tickets/efs?eventoId=&usuario=` | EFS | Archivos presentes en el EFS |
| GET | `/api/tickets/s3?eventoId=&usuario=` | S3 | Objetos presentes en el bucket |
| DELETE | `/api/tickets/efs` | EFS temporal | Borra de EFS los tickets ya respaldados en S3 |
| GET | `/api/eventos/estadisticas` | Estadísticas | Ventas y reservas de todos los eventos |
| GET | `/api/eventos/{id}/estadisticas` | Estadísticas | Ventas y reservas de un evento |
| GET | `/actuator/health` | | Estado de la app (usado por el pipeline) |

Ejemplo de estadísticas:

```json
{ "eventoId": 1, "evento": "Concierto Rock Andino", "totalReservas": 2, "reservasConTicket": 2,
  "reservasSinTicket": 0, "entradasVendidas": 3, "montoVendido": 75000.00, "clientesUnicos": 2,
  "ticketsGenerados": 3, "ticketsActivos": 2, "ticketsEnS3": 2, "ticketsSoloEfs": 0, "ticketsEliminados": 1 }
```

### Eventos y reservas (semanas 1 y 2)

| Método | Ruta | Descripción |
|---|---|---|
| GET / POST | `/api/eventos` | Lista / crea eventos |
| GET | `/api/eventos/{id}` | Detalle de un evento |
| POST | `/api/compras` | Crea una reserva: `{"eventoId":1,"nombreCliente":"Juan Pérez","emailCliente":"juan.perez@mail.com","cantidad":2}` |
| GET / PUT | `/api/compras/{n}` | Consulta / corrige una reserva |
| GET/POST/PUT/DELETE | `/api/resumenes/{n}/...` | Resumen de compra en PDF y en S3 (semana 2) |

---

## Guía de despliegue paso a paso (AWS Academy Learner Lab)

> Todo en la región **us-east-1** y en la **VPC por defecto**.

### 1. Bucket S3

1. Consola AWS → **S3** → *Create bucket*.
2. Nombre único, ej. `eventos-tickets-tunombre`. Deja el bloqueo de acceso público activado.
3. Ese nombre va en `S3_BUCKET`.

### 2. Security groups

En **EC2 → Security Groups** crea dos:

| Nombre | Reglas de entrada |
|---|---|
| `sg-eventos-ec2` | SSH 22 desde *My IP* (o 0.0.0.0/0 para que GitHub Actions pueda entrar), TCP 8080 desde 0.0.0.0/0 |
| `sg-eventos-efs` | NFS 2049 con origen **`sg-eventos-ec2`** |

> GitHub Actions se conecta por SSH desde IPs variables, por eso el puerto 22 debe quedar abierto a `0.0.0.0/0` (la autenticación es por llave).

### 3. Amazon EFS

1. Consola → **EFS** → *Create file system* → *Customize*.
2. Nombre `eventos-efs`, VPC por defecto. En *Network access* deja los mount targets en todas las subredes y **reemplaza el security group por `sg-eventos-efs`**.
3. Crea y anota el **File system ID** (`fs-xxxxxxxx`).

### 4. Instancia EC2

1. **Launch instance** → Amazon Linux 2023, `t2.micro`/`t3.small`.
2. Key pair: crea una (`eventos-key.pem`) y guárdala.
3. Network: VPC por defecto, IP pública habilitada, security group `sg-eventos-ec2`.
4. *Advanced details → IAM instance profile*: **LabInstanceProfile** (da acceso a S3 sin escribir credenciales).
5. Conéctate y prepara la instancia con el script del repo:
   ```bash
   scp -i eventos-key.pem scripts/setup-ec2.sh ec2-user@IP_PUBLICA:~
   ssh -i eventos-key.pem ec2-user@IP_PUBLICA
   bash setup-ec2.sh fs-xxxxxxxx     # instala Docker, monta el EFS en /mnt/efs
   ```
6. Base de datos, elige una opción:
   - **Oracle Cloud:** copia el wallet a la EC2 (`scp -i eventos-key.pem -r wallet ec2-user@IP_PUBLICA:~/wallet`) y define las variables `DB_*` y `TNS_ADMIN`.
   - **Sin Oracle:** usa `SPRING_PROFILES_ACTIVE=h2`. La base H2 queda en un archivo en `~/data` de la EC2 y se conserva entre despliegues.
7. En la EC2 crea `~/eventos.env` a partir de [eventos.env.example](eventos.env.example) con tus valores.

### 5. Docker Hub y GitHub Actions

1. Docker Hub → *Account settings → Personal access tokens* → token **Read & Write**.
2. Sube el proyecto a GitHub en la rama `main`.
3. Repo → *Settings → Secrets and variables → Actions*:

| Secret | Valor |
|---|---|
| `DOCKERHUB_USERNAME` | usuario de Docker Hub |
| `DOCKERHUB_TOKEN` | token creado |
| `EC2_HOST` | IP pública de la EC2 |
| `EC2_USER` | `ec2-user` |
| `EC2_SSH_KEY` | contenido completo del `.pem` |

4. `git push` a `main`. El workflow:
   1. compila y ejecuta los tests (incluye un test del flujo completo de tickets),
   2. construye y publica `usuario/eventos-api:latest` y `usuario/eventos-api:<sha>` en Docker Hub,
   3. por SSH verifica que el EFS esté montado, hace `docker pull`, recrea el contenedor con los volúmenes de EFS y wallet, y espera a que `/actuator/health` responda **UP**.
5. Prueba: `http://IP_PUBLICA:8080/api/eventos`

### Problemas frecuentes

| Síntoma | Solución |
|---|---|
| El deploy falla con `ssh: handshake failed` / timeout | La IP de la EC2 cambió al reiniciar el lab → actualiza `EC2_HOST`. Revisa que el puerto 22 esté abierto |
| `el EFS no está montado en /mnt/efs` | `sudo mount /mnt/efs`; si queda colgado, revisa que `sg-eventos-efs` permita 2049 desde `sg-eventos-ec2` |
| 502 `Unable to load credentials` al usar S3 | La EC2 no tiene `LabInstanceProfile`, o el contenedor no alcanza los metadatos: EC2 → *Actions → Instance settings → Modify instance metadata options* → *Metadata response hop limit* = **2** |
| 502 `Access Denied` en S3 | Revisa `S3_BUCKET` y `AWS_REGION` en `~/eventos.env` |
| Health check DOWN por la base de datos | Revisa wallet en `~/wallet` y las variables `DB_*` |

## Probar en el PC

```bash
# PowerShell: $env:AWS_ACCESS_KEY_ID="..." etc. (Learner Lab → AWS Details → AWS CLI)
export AWS_ACCESS_KEY_ID=... AWS_SECRET_ACCESS_KEY=... AWS_SESSION_TOKEN=...
export S3_BUCKET=eventos-tickets-tunombre
mvn spring-boot:run -Dspring-boot.run.profiles=local   # H2 en memoria, EFS simulado en ./efs-local
```

Tests: `mvn test` (no requieren AWS: el flujo de tickets usa un S3 simulado en memoria).

## Pruebas con Postman

Importa [postman/CDY2204-eventos-api.postman_collection.json](postman/CDY2204-eventos-api.postman_collection.json) y cambia la variable `baseUrl` a `http://IP_PUBLICA:8080`. La carpeta **Semana 3** está ordenada para la demo y guarda `numeroResumen` y `ticketId` automáticamente. Para guardar un PDF o ZIP: **Send ▾ → Send and Download**.

---

## Guion del video (Teams), según la pauta

| # | Criterio (puntos) | Qué mostrar |
|---|---|---|
| — | Intro | Integrantes, caso y diagrama de arquitectura |
| 6 | Pipeline (20) | Hacer un cambio menor y `git push` a `main` → workflow en verde (build, tests, push, deploy, health) → imagen nueva en Docker Hub → `sudo docker ps` en la EC2 |
| 1 | EFS (15) | Consola EFS (file system y mount targets), `df -h /mnt/efs` en la EC2. Postman 1–3: crear reserva, generar tickets, `GET /api/tickets/efs`, y `ls -R /mnt/efs/tickets` en la EC2 |
| 2 | Subida a S3 (10) | Consola S3: carpetas `evento1/juan.perez_mail.com/ticket00N.pdf` creadas automáticamente. Postman 5–7: generar con `subirS3=false`, subir manualmente, 409 al repetir |
| 4 | Descarga (10) | Postman 8–10: un ticket, ZIP por evento y ZIP por usuario; abrir los PDF |
| 3 | Modificar en S3 (15) | Postman 11–12: cambiar titular/asiento → `versionArchivo` 2 → descargar y mostrar el PDF actualizado; en S3 cambia la fecha de modificación |
| 5 | Historial (10) | Postman 13–13c: historial completo y con filtros por evento, usuario, estado y fechas |
| — | Eliminar | Postman 15–15c: eliminar un ticket, mostrar que desaparece de S3 y EFS, 404 al repetir, y que queda en el historial como ELIMINADO |
| — | Estadísticas | Postman 16–17: ventas y reservas por evento |
| — | Temporal | Postman 18: limpiar EFS (ya respaldado en S3) y `GET /api/tickets/efs` vacío |
| 7 | Cierre (20) | Resumen de cómo cada requisito quedó cubierto |

## Entregables

- Link del video de Teams.
- Link del repositorio en GitHub.
- `.zip` con la documentación: este README, la colección Postman y capturas (workflow en verde, Docker Hub, EC2, EFS, S3).
