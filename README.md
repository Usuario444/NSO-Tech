# NSO-Tech (Comercio BD2)

Panel administrativo web con persistencia híbrida (**PostgreSQL** para clientes, productos, pedidos y detalles; **MongoDB** para comentarios y preferencias vinculados por `id_cliente`), construido con **Java 21**, **Spring Boot 4.2.0** y frontend nativo en HTML, CSS y JavaScript.

## Requisitos

- **Java 21** (el proyecto incluye el wrapper `./mvnw` / `.\mvnw.cmd`).
- **Base de datos:** proyecto en Supabase (Session Pooler en puerto `5432` con `sslmode=verify-full`) y clúster en MongoDB Atlas (`mongodb+srv`).
- **Para preparar bases o respaldos en Windows:** cliente `psql` (PostgreSQL 18).

## Cómo levantarlo

1. **Si las bases están vacías (primera vez):**
   - Copia `.env.cloud.example` como `.env.cloud` y completa las credenciales (`PG_ADMIN_*`, `MONGODB_URI`, `MONGODB_ADMIN_URI`).
   - Ejecuta:
     ```powershell
     powershell -NoProfile -ExecutionPolicy RemoteSigned -File .\scripts\Preparar-Bases.ps1
     ```
     Esto crea el esquema, los permisos y genera `.env.runtime.cloud`.
   - *(Si ya compartes las bases preparadas con tu equipo, coloca directamente `.env.runtime.cloud` en la raíz del proyecto).*

2. **Arranca la aplicación** (`pom.xml` importa `.env.runtime.cloud` automáticamente):
   ```powershell
   .\mvnw.cmd spring-boot:run
   ```
   *(En macOS/Linux: `./mvnw spring-boot:run`, o `mvn spring-boot:run` si tienes Maven instalado).*

3. Abre **`http://127.0.0.1:8080`** e inicia sesión como administrador usando `APP_USER` y `APP_PASSWORD` de `.env.runtime.cloud`. *(En despliegue público por HTTPS configura `APP_SECURE_COOKIE=true`).*

## Pruebas y respaldos

- **Pruebas unitarias y de contrato HTTP (offline):**
  ```powershell
  .\mvnw.cmd test
  ```
- **Respaldos ZIP desde el panel:** ejecuta `.\scripts\Habilitar-Respaldos.ps1` para generar `.env.maintenance` y activa `BACKUP_MAINTENANCE_CONFIRMED=true` únicamente durante la ventana sin escritores externos.
