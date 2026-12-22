package bo.edu.univalle.sgcp

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/*
 * Sprint 6 · Catálogo sin señal. El teléfono guarda:
 *  - el catálogo tal como estaba en el servidor la última vez que se descargó (la «base»);
 *  - cada cambio que el dueño hace sin señal, en orden, hasta que el servidor lo confirma.
 * Lo que se ve en la app es la base con los cambios sin subir encima. La base no se toca al editar: así, al subir,
 * se le puede decir al servidor qué había antes y él sabe si otra persona cambió lo mismo mientras tanto.
 */

/** Un producto como estaba en el servidor. Los importes van como texto («45.00») para no perder centavos. */
@Entity(tableName = "catalogo_productos")
data class ProductoBase(
    @PrimaryKey val id: String,
    val codigo: String,
    val nombre: String,
    val presentacion: String,
    val unidad: String,
    val descripcion: String,
    val activo: Boolean,
    val clasificacionId: String,
    val clasificacion: String,
    val version: Int,
    val precioVenta: String?,
    val costo: String?,
    /** El último precio abierto (aunque esté programado): se manda como «precio que había» al subir uno nuevo. */
    val precioBase: String?,
    /** Texto del precio programado para más adelante, si hay uno. */
    val programado: String?,
    /** Identificadores de las fotos en el servidor, la portada primero, separados por coma. */
    val fotos: String
)

@Entity(tableName = "catalogo_clasificaciones")
data class ClasificacionBase(@PrimaryKey val id: String, val codigo: String, val nombre: String)

/**
 * Un cambio hecho en el teléfono. [clave] la manda la app al subir: si el envío se repite, el servidor no lo aplica dos veces.
 * [datos] es el JSON de [DatosCambio]. [escritoEn] es cuándo se escribió (hora del teléfono); [creadoEn] da el orden de envío.
 */
@Entity(tableName = "catalogo_cambios", indices = [Index("productoId"), Index("estado")])
data class CambioLocal(
    @PrimaryKey val clave: String,
    val productoId: String,
    val tipo: String,
    val datos: String,
    val escritoEn: Long,
    val creadoEn: Long,
    val estado: String,
    val mensaje: String?,
    /** JSON de la lista de [Choque] cuando el servidor respondió CONFLICTO. */
    val conflictos: String?,
    val sigueValiendo: Boolean
)

@Dao
interface CatalogoDao {
    @Query("SELECT * FROM catalogo_productos ORDER BY nombre")
    suspend fun productos(): List<ProductoBase>

    @Query("SELECT * FROM catalogo_productos WHERE id = :id")
    suspend fun producto(id: String): ProductoBase?

    @Query("SELECT * FROM catalogo_clasificaciones ORDER BY nombre")
    suspend fun clasificaciones(): List<ClasificacionBase>

    @Query("DELETE FROM catalogo_productos")
    suspend fun vaciarProductos()

    @Query("DELETE FROM catalogo_clasificaciones")
    suspend fun vaciarClasificaciones()

    @Upsert suspend fun guardarProductos(p: List<ProductoBase>)
    @Upsert suspend fun guardarClasificaciones(c: List<ClasificacionBase>)

    /** Reemplaza la base por la descarga nueva. Los cambios sin subir no se tocan. */
    @Transaction
    suspend fun reemplazarBase(productos: List<ProductoBase>, clasificaciones: List<ClasificacionBase>) {
        vaciarProductos(); vaciarClasificaciones()
        guardarProductos(productos); guardarClasificaciones(clasificaciones)
    }

    @Query("SELECT * FROM catalogo_cambios ORDER BY creadoEn, clave")
    suspend fun cambios(): List<CambioLocal>

    @Query("SELECT * FROM catalogo_cambios WHERE estado = :estado ORDER BY creadoEn, clave")
    suspend fun cambiosEn(estado: String): List<CambioLocal>

    @Query("SELECT * FROM catalogo_cambios WHERE clave = :clave")
    suspend fun cambio(clave: String): CambioLocal?

    @Upsert suspend fun guardarCambio(c: CambioLocal)

    @Query("DELETE FROM catalogo_cambios WHERE clave = :clave")
    suspend fun quitarCambio(clave: String)

    /** Los subidos o descartados de hace más de una semana ya no se muestran. */
    @Query("DELETE FROM catalogo_cambios WHERE estado IN ('SUBIDO', 'DESCARTADO') AND creadoEn < :antes")
    suspend fun limpiar(antes: Long)

    @Query("SELECT COUNT(*) FROM catalogo_cambios WHERE estado IN ('PENDIENTE', 'ENVIANDO')")
    suspend fun sinSubir(): Int
}

/** De la versión 1 (solo reparto) a la 2: se agregan las tablas del catálogo sin señal. Las capturas del reparto no se tocan. */
val MIGRACION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `catalogo_productos` (`id` TEXT NOT NULL, `codigo` TEXT NOT NULL, `nombre` TEXT NOT NULL, " +
                "`presentacion` TEXT NOT NULL, `unidad` TEXT NOT NULL, `descripcion` TEXT NOT NULL, `activo` INTEGER NOT NULL, " +
                "`clasificacionId` TEXT NOT NULL, `clasificacion` TEXT NOT NULL, `version` INTEGER NOT NULL, `precioVenta` TEXT, " +
                "`costo` TEXT, `precioBase` TEXT, `programado` TEXT, `fotos` TEXT NOT NULL, PRIMARY KEY(`id`))"
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS `catalogo_clasificaciones` (`id` TEXT NOT NULL, `codigo` TEXT NOT NULL, `nombre` TEXT NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `catalogo_cambios` (`clave` TEXT NOT NULL, `productoId` TEXT NOT NULL, `tipo` TEXT NOT NULL, " +
                "`datos` TEXT NOT NULL, `escritoEn` INTEGER NOT NULL, `creadoEn` INTEGER NOT NULL, `estado` TEXT NOT NULL, `mensaje` TEXT, " +
                "`conflictos` TEXT, `sigueValiendo` INTEGER NOT NULL, PRIMARY KEY(`clave`))"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_catalogo_cambios_productoId` ON `catalogo_cambios` (`productoId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_catalogo_cambios_estado` ON `catalogo_cambios` (`estado`)")
    }
}
