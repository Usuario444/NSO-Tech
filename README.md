# NSO-Tech (Comercio BD2)

Panel administrativo web con persistencia híbrida (**PostgreSQL** para clientes, productos, pedidos y detalles; **MongoDB** para comentarios y preferencias vinculados por `id_cliente`), construido con **Java 21**, **Spring Boot 4.2.0** y frontend nativo en HTML, CSS y JavaScript.

## Requisitos

- **Java 21** (el proyecto incluye el wrapper `./mvnw` / `.\mvnw.cmd`).
- **Base en la nube:** proyecto en Supabase (Session Pooler en puerto `5432` con `sslmode=verify-full`) y clúster en MongoDB Atlas (`mongodb+srv`).
- **Modo local en Windows (opcional):** PostgreSQL 18, MongoDB Community 9 y `psql`.

## Cómo levantarlo (Supabase y MongoDB Atlas)

1. **Si las bases están vacías (primera vez):**
   - Copia `.env.cloud.example` como `.env.cloud` y completa las credenciales (`PG_ADMIN_*`, `MONGODB_URI`, `MONGODB_ADMIN_URI`).
   - Ejecuta:
     ```powershell
     powershell -NoProfile -ExecutionPolicy RemoteSigned -File .\scripts\Preparar-Bases.ps1
     ```
     Esto crea el esquema, los permisos y genera `.env.runtime.cloud`.
   - *(Si ya compartes las bases preparadas con tu equipo, coloca directamente el archivo `.env.runtime.cloud` en la raíz del proyecto).*

2. **Arranca la aplicación** (`pom.xml` importa `.env.runtime.cloud` automáticamente):
   ```powershell
   .\mvnw.cmd spring-boot:run
   ```
   *(En macOS/Linux: `./mvnw spring-boot:run`, o `mvn spring-boot:run` si tienes Maven instalado).*

3. Abre **`http://127.0.0.1:8080`** e inicia sesión como administrador usando `APP_USER` y `APP_PASSWORD` de `.env.runtime.cloud`. *(En despliegue público por HTTPS configura `APP_SECURE_COOKIE=true`).*

## Cómo levantarlo en local (Windows, sin nube)

1. Prepara instancias dedicadas en `.local/` (puertos `55432` y `57017`) y genera `.env.runtime.local`:
   ```powershell
   powershell -NoProfile -ExecutionPolicy RemoteSigned -File .\scripts\Local.ps1
   ```
2. Carga `.env.runtime.local` y arranca con Maven:
   ```powershell
   powershell -NoProfile -ExecutionPolicy RemoteSigned -Command "& '.\scripts\Importar-Entorno.ps1' '.env.runtime.local'; & '.\mvnw.cmd' spring-boot:run"
   ```
3. Abre **`http://127.0.0.1:18080`** con `APP_USER` y `APP_PASSWORD` de `.env.runtime.local`.

## Pruebas y utilidades

- **Pruebas unitarias y de contrato HTTP (offline):**
  ```powershell
  .\mvnw.cmd test
  ```
- **Pruebas de integración aisladas** (solo contra bases locales `ecommerce_test_*` dedicadas):
  ```powershell
  powershell -NoProfile -ExecutionPolicy RemoteSigned -File .\scripts\Probar.ps1 -IntegracionAislada -Entorno .\ruta-a-env-aislado
  ```
- **Respaldos ZIP desde el panel:** habilita las cuentas con `.\scripts\Habilitar-Respaldos.ps1` y activa `BACKUP_MAINTENANCE_CONFIRMED=true` en `.env.maintenance` únicamente durante la ventana sin escritores externos.
- **Carga sintética (opcional):** disponible en `scripts/cargar_datos_sinteticos.py` (`pip install -r scripts/requirements-datos.txt`).
