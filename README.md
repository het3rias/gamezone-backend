# GameZone – Backend (Spring Boot)

API REST versionada en `/api/v1` con JWT, roles, MySQL y Swagger. DSY1104 – Evaluación Final Transversal.

## Requisitos
Java 21, Maven y MySQL (XAMPP). La base `gamezone` se crea sola.

## Ejecutar
```bash
mvn spring-boot:run                                   # MySQL en localhost:3306, usuario root sin clave
mvn spring-boot:run -Dspring-boot.run.profiles=h2     # sin MySQL (memoria)
```
Variables opcionales: `DB_USER`, `DB_PASSWORD`, `JWT_SECRET`.
Swagger: http://localhost:8080/swagger-ui.html

## Pruebas
```bash
mvn test             # 34 pruebas (unitarias e integración con H2)
```

## Cuentas de prueba (clave `1234`)
admin@duoc.cl (ADMIN) · vendedor@duoc.cl (VENDEDOR) · cliente@gmail.com (CLIENTE)
