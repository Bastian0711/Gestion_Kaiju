package com.example.appkaiju.stock.model

/**
 * Los 4 roles de Kaiju Stock. Usan los mismos nombres que el microservicio ms-usuarios.
 * Cada rol guarda sus propios permisos: así están en un solo lugar (encapsulamiento).
 */
enum class Rol(
    val etiqueta: String,
    val nombreRemoto: String,
    val gestionaProductos: Boolean,   // crear productos
    val registraMovimientos: Boolean, // entradas, salidas, ajustes y kardex
    val registraVentas: Boolean,
    val compraEnCatalogo: Boolean,
    val gestionaUsuarios: Boolean     // pantalla "Usuarios (microservicio)"
) {
    ADMIN(
        etiqueta = "Administrador", nombreRemoto = "admin",
        gestionaProductos = true, registraMovimientos = true, registraVentas = true,
        compraEnCatalogo = false, gestionaUsuarios = true
    ),
    VENDEDOR(
        etiqueta = "Vendedor", nombreRemoto = "vendedor",
        gestionaProductos = false, registraMovimientos = false, registraVentas = true,
        compraEnCatalogo = false, gestionaUsuarios = false
    ),
    CONTRATISTA(
        etiqueta = "Contratista de bodega", nombreRemoto = "contratista",
        gestionaProductos = false, registraMovimientos = true, registraVentas = false,
        compraEnCatalogo = false, gestionaUsuarios = false
    ),
    CLIENTE(
        etiqueta = "Cliente", nombreRemoto = "cliente",
        gestionaProductos = false, registraMovimientos = false, registraVentas = false,
        compraEnCatalogo = true, gestionaUsuarios = false
    );

    /** Personal de la tienda (todos menos el cliente): ve el resumen del inicio. */
    val esPersonal: Boolean get() = this != CLIENTE

    /** Ve la lista de productos: quien los crea o quien mueve su stock. */
    val veProductos: Boolean get() = gestionaProductos || registraMovimientos

    companion object {
        /** Convierte el rol del microservicio ("vendedor") en el de la app. Si no lo conoce, CLIENTE. */
        fun desdeRemoto(nombre: String?): Rol =
            entries.firstOrNull { it.nombreRemoto == nombre?.trim()?.lowercase() } ?: CLIENTE
    }
}

enum class TipoProducto { VESTUARIO, TECNOLOGIA, INSUMO_PERECIBLE, GENERAL }

enum class TipoMovimiento { ENTRADA, SALIDA, AJUSTE, VENTA, ANULACION_VENTA }

enum class EstadoVenta { ACTIVA, ANULADA }


enum class EstadoStock { NORMAL, BAJO, AGOTADO }