# Kaiju Stock

App Android para controlar el inventario de una tienda de artículos Kaiju: productos, stock, movimientos (entradas, salidas, ajustes) y ventas, con distintos roles de usuario.

Proyecto de **DSY1105 - Desarrollo de Aplicaciones Móviles** (Duoc UC), Evaluación Final Transversal. Los datos son ficticios.

## Integrantes (Grupo 6)

- Bastián Araneda
- Cristóbal Aguilera
- Misael Concha

## Funcionalidades

**Usuarios**
- Inicio de sesión (login unificado: primero consulta el microservicio y, si no hay internet, usa las cuentas guardadas en el celular).
- Registro de clientes con validación por campo.
- **Recuperar contraseña**: el usuario se la pide al administrador, que le asigna una nueva desde "Usuarios (microservicio)".
- **Mi perfil**: cambiar nombre y contraseña.

**4 roles con permisos distintos**

| Rol | Qué puede hacer |
|---|---|
| Administrador | Todo: productos, movimientos, ventas y gestión de usuarios del microservicio |
| Vendedor | Registrar ventas y ver el historial |
| Contratista de bodega | Ver productos y registrar entradas, salidas y ajustes de stock |
| Cliente | Catálogo y carrito |

**Inventario**
- Productos con foto (cámara o galería), búsqueda y estado de stock (Normal, Bajo, Agotado).
- Movimientos de stock y kardex (historial por producto).
- Ventas con varios productos, que descuentan el stock en una sola transacción.
- Notificación cuando un producto queda con stock bajo.

**Microservicio de usuarios**
- CRUD de usuarios (crear, listar, editar, desactivar) y restablecer contraseñas.
- La lista se actualiza sola cada 5 segundos, así que lo que se crea en un celular aparece en otro.

**Indicadores económicos (API externa)**
- Dólar, euro, UF y UTM del día en el inicio, y el precio de cada producto en dólares.
- Si mindicador.cl falla, se usa una API de respaldo (open.er-api.com) para el dólar y el euro.

## Tecnologías

- Kotlin + Jetpack Compose (Material 3)
- MVVM (ViewModel + StateFlow)
- Room (base de datos local)
- Retrofit + Gson (APIs)
- Kotest + MockK + JaCoCo (pruebas)
- Backend: Spring Boot 3 (Java 21), PostgreSQL en AWS RDS, desplegado en AWS EC2

## Estructura

Paquete `com.example.appkaiju.stock`:

| Carpeta | Qué tiene |
|---|---|
| `ui/screens`, `ui/components` | Pantallas y componentes (View) |
| `viewmodel/` | Lógica de cada pantalla y validaciones |
| `repository/` | Reglas de negocio y acceso a datos |
| `model/` | Entidades, roles y reglas de stock |
| `data/` | Room (base de datos, DAOs) y `AppContainer` |
| `data/remote/`, `data/model/` | Retrofit: endpoints y modelos JSON |
| `navigation/` | Rutas entre pantallas |

## APIs y endpoints

**API externa**

| Método | URL | Uso |
|---|---|---|
| GET | `https://mindicador.cl/api` | Dólar, euro, UF y UTM |
| GET | `https://open.er-api.com/v6/latest/USD` | Respaldo del dólar y el euro |

**Microservicio propio: ms-usuarios** (`http://18.212.243.17:8081/`) · Swagger: `http://18.212.243.17:8081/swagger-ui.html`

| Método | Endpoint | Uso en la app |
|---|---|---|
| POST | `/api/v1/auth/login` | Iniciar sesión (devuelve el token JWT) |
| PUT | `/api/v1/auth/password` | Cambiar mi contraseña (Mi perfil) |
| GET | `/api/v1/usuarios` | Listar usuarios (admin) |
| POST | `/api/v1/usuarios` | Crear usuario (admin) |
| PUT | `/api/v1/usuarios/{id}` | Editar usuario o mi perfil |
| PUT | `/api/v1/usuarios/{id}/password` | Restablecer contraseña (admin) |
| DELETE | `/api/v1/usuarios/{id}` | Desactivar usuario (admin) |

Código del backend: https://github.com/MisaelCtrlv/backendfs_dos

## Cómo ejecutar

**App**
1. Clonar el repositorio y abrirlo en Android Studio.
2. Esperar el Gradle Sync.
3. Conectar un celular con depuración USB (o un emulador con Android 10 o superior) y presionar **Run**.

**Microservicio (en la EC2)**
```
cd backendfs_dos
nohup ./ejecutar.sh ms-usuarios > usuarios.log 2>&1 &
```
La base de datos RDS tiene que estar disponible. La IP de la EC2 cambia cada vez que se reinicia el laboratorio de AWS Academy. Si cambia, hay que actualizar `URL_USUARIOS` en `RetrofitInstance.kt` y volver a generar el APK.

## Usuarios de prueba

| Rol | Correo | Contraseña | Dónde está |
|---|---|---|---|
| Administrador | admin@kaiju.cl | Admin123 | Local (Room) |
| Cliente | cliente@kaiju.cl | Cliente123 | Local (Room) |
| Administrador | admin@maestros.cl | Admin.Ferre26x | Microservicio |
| Vendedor | vendedor@maestros.cl | Vende.Ferre26x | Microservicio |
| Contratista | contratista@maestros.cl | Contra.Ferre26x | Microservicio |
| Cliente | cliente@maestros.cl | Cliente.Ferre26x | Microservicio |

## Pruebas

- **178 pruebas unitarias** (Kotest + MockK), todas pasan.
- **Cobertura con JaCoCo: 96 %** de instrucciones y 84 % de ramas.
- **7 pruebas de interfaz** (Compose UI Test) en el celular.

```
.\gradlew testDebugUnitTest
.\gradlew jacocoTestReport
.\gradlew connectedDebugAndroidTest
```

Reporte de cobertura: `app/build/reports/jacoco/jacocoTestReport/html/index.html`.
Capturas en `docs/capturas/`.

## APK firmado

- APK: `apk/KaijuStock-v2.0-release.apk`
- Llave: `keystore/kaiju-release.jks` (alias `kaiju`)
- Las contraseñas van en `keystore.properties`, que **no se sube a GitHub** (hay una plantilla: `keystore.properties.example`).
- `build.gradle.kts` lee ese archivo en `signingConfigs` y firma la versión release.

## Links

- ERS: https://drive.google.com/drive/folders/1A5b_aJWwqVYcsd6SF70FAP3Yk5CCPovK?usp=sharing
