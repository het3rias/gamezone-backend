# GameZone – Backend (Spring Boot)

API REST versionada en `/api/v1` con JWT, roles, MySQL y Swagger. DSY1104 – Evaluación Final Transversal.

## Requisitos
Java 21, Maven y MySQL (XAMPP). La base `gamezone` se crea sola.

## Ejecutar
```bash
mvn spring-boot:run                                   # MySQL en localhost:3306, usuario root sin clave
mvn spring-boot:run -Dspring-boot.run.profiles=h2     # sin MySQL (memoria)
```
Variables opcionales: `DB_USER`, `DB_PASSWORD`, `JWT_SECRET`, `GOOGLE_CLIENT_ID` (habilita `POST /api/v1/auth/google`), `BACKEND_URL` (por defecto `http://localhost:8080`, donde Webpay devuelve al cliente) y `FRONTEND_URL` (por defecto `http://localhost:5173`, a donde se redirige al cliente tras pagar).

## Pago con Webpay Plus (ambiente de integración de Transbank)
SDK oficial `transbank-sdk-java` 6.2.1 con las credenciales públicas de pruebas: no hay cobros reales. Endpoints: `POST /api/v1/pagos/webpay/iniciar` (requiere sesión), `GET|POST /api/v1/pagos/webpay/retorno` y `GET /api/v1/pagos/webpay/resultado?token=`. La orden queda `PENDIENTE` (stock reservado) hasta que Webpay confirma; si se anula o vence pasa a `RECHAZADA` / `EXPIRADA` y se devuelve el stock (tarea programada cada 5 min, vence a los 15 min).
Tarjeta de prueba: VISA `4051 8856 0044 6623`, CVV `123`, fecha futura; banco de prueba RUT `11.111.111-1`, clave `123`.
Si ya tenías la base `gamezone` creada con una versión anterior, Hibernate agrega las columnas nuevas (`token_webpay`, `orden_compra`, `codigo_autorizacion`); si el arranque falla, borra la base `gamezone` y vuelve a iniciar.
Swagger: http://localhost:8080/swagger-ui.html

## Pruebas
```bash
mvn test             # 54 pruebas (unitarias e integración con H2)
```

## Cuentas de prueba (clave `1234`)
admin@duoc.cl (ADMIN) · vendedor@duoc.cl (VENDEDOR) · cliente@gmail.com (CLIENTE)

## Correos de bienvenida y boleta
Se envían con Spring Mail (SMTP) al crear una cuenta y al confirmarse un pago (Webpay Plus o simulado). Sin `MAIL_USER` no se envía nada (solo un aviso en el log) y todo lo demás funciona igual.
En PowerShell, antes de iniciar el backend (con Gmail, usando una *contraseña de aplicación* de 16 letras: Cuenta de Google › Seguridad › Verificación en dos pasos › Contraseñas de aplicaciones):
```
$env:MAIL_USER="tucuenta@gmail.com"
$env:MAIL_PASSWORD="abcdefghijklmnop"
mvn spring-boot:run
```
Variables opcionales: `MAIL_HOST` (por defecto `smtp.gmail.com`), `MAIL_PORT` (587) y `MAIL_FROM`.
