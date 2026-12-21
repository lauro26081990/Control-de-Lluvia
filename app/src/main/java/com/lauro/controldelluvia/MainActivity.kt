package com.lauro.controldelluvia

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.content.FileProvider
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.room.*
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.util.Locale

@Entity(tableName = "lluvias")
data class Lluvia(@PrimaryKey(autoGenerate = true) val id: Int = 0, val fecha: String, val rancho: String, val milimetros: Double)

@Dao
interface LluviaDao {
    @Query("SELECT * FROM lluvias ORDER BY fecha DESC, id DESC") suspend fun todos(): List<Lluvia>
    @Insert suspend fun insertar(registro: Lluvia)
    @Update suspend fun actualizar(registro: Lluvia)
    @Delete suspend fun eliminar(registro: Lluvia)
}

@Database(entities = [Lluvia::class], version = 1, exportSchema = false)
abstract class LluviaDb : RoomDatabase() {
    abstract fun dao(): LluviaDao
    companion object {
        @Volatile private var INSTANCE: LluviaDb? = null
        fun obtener(context: Context): LluviaDb = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(context.applicationContext, LluviaDb::class.java, "control_lluvia.db").build().also { INSTANCE = it }
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dao = LluviaDb.obtener(this).dao()
        setContent { MaterialTheme(colorScheme = lightColorScheme(primary = androidx.compose.ui.graphics.Color(0xFF176B45))) { Pantalla(dao) } }
    }
}

private fun compartirReporte(context: Context, registros: List<Lluvia>) {
    val ranchos = listOf("Laguna Blanca", "Pista", "Adelita", "Manolín", "Mata Larga")
    val ancho = 1200
    val alto = 1800
    val bitmap = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = android.graphics.Color.rgb(246, 249, 247)
    canvas.drawColor(p.color)
    p.color = android.graphics.Color.rgb(23, 107, 69)
    canvas.drawRect(0f, 0f, ancho.toFloat(), 250f, p)
    p.color = android.graphics.Color.WHITE
    p.textSize = 68f
    p.isFakeBoldText = true
    canvas.drawText("REPORTE DE LLUVIA", 70f, 110f, p)
    p.textSize = 34f
    p.isFakeBoldText = false
    val desde = registros.minOfOrNull { it.fecha } ?: "Sin registros"
    val hasta = registros.maxOfOrNull { it.fecha } ?: "Sin registros"
    canvas.drawText("Periodo: $desde al $hasta", 70f, 180f, p)

    val total = registros.sumOf { it.milimetros }
    p.color = android.graphics.Color.rgb(23, 61, 48)
    p.textSize = 42f
    p.isFakeBoldText = true
    canvas.drawText("ACUMULADO GENERAL", 70f, 345f, p)
    p.textSize = 86f
    canvas.drawText(String.format(Locale.getDefault(), "%.1f mm", total), 70f, 455f, p)

    p.textSize = 42f
    canvas.drawText("LLUVIA POR RANCHO", 70f, 585f, p)
    p.isFakeBoldText = false
    val valores = ranchos.map { nombre -> nombre to registros.filter { it.rancho == nombre }.sumOf { it.milimetros } }
    var y = 665f
    val maximo = (valores.maxOfOrNull { it.second } ?: 0.0).coerceAtLeast(1.0)
    valores.forEach { (nombre, valor) ->
        p.color = android.graphics.Color.rgb(35, 54, 45)
        p.textSize = 34f
        canvas.drawText(nombre, 70f, y, p)
        canvas.drawText(String.format(Locale.getDefault(), "%.1f mm", valor), 850f, y, p)
        p.color = android.graphics.Color.rgb(220, 231, 224)
        canvas.drawRoundRect(RectF(70f, y + 25f, 1080f, y + 75f), 18f, 18f, p)
        p.color = android.graphics.Color.rgb(31, 139, 91)
        val anchoBarra = (1010.0 * valor / maximo).toFloat().coerceAtLeast(if (valor > 0) 8f else 0f)
        canvas.drawRoundRect(RectF(70f, y + 25f, 70f + anchoBarra, y + 75f), 18f, 18f, p)
        y += 155f
    }
    p.color = android.graphics.Color.rgb(95, 110, 101)
    p.textSize = 27f
    canvas.drawText("Registros incluidos: ${registros.size}", 70f, 1570f, p)
    canvas.drawText("Control de Lluvia · Reporte generado desde la aplicación", 70f, 1640f, p)

    val dir = File(context.cacheDir, "reportes").apply { mkdirs() }
    val archivo = File(dir, "reporte_lluvia.png")
    FileOutputStream(archivo).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    bitmap.recycle()
    val uri: Uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", archivo)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Compartir reporte de lluvia"))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Pantalla(dao: LluviaDao) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var fecha by remember { mutableStateOf(LocalDate.now().toString()) }
    var rancho by remember { mutableStateOf("Laguna Blanca") }
    var mm by remember { mutableStateOf("") }
    var registros by remember { mutableStateOf(listOf<Lluvia>()) }
    var editarId by remember { mutableStateOf<Int?>(null) }
    var expandido by remember { mutableStateOf(false) }
    val ranchos = listOf("Laguna Blanca", "Pista", "Adelita", "Manolín", "Mata Larga")
    fun cargar() { scope.launch { registros = dao.todos() } }
    LaunchedEffect(Unit) { cargar() }
    val total = registros.sumOf { it.milimetros }
    val mes = registros.filter { it.fecha.startsWith(LocalDate.now().toString().take(7)) }.sumOf { it.milimetros }
    Scaffold(topBar = { TopAppBar(title = { Text("🌧 Control de Lluvia") }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text("Registro de precipitación", style = MaterialTheme.typography.titleLarge) }
            item { OutlinedTextField(fecha, { fecha = it }, label = { Text("Fecha (AAAA-MM-DD)") }, modifier = Modifier.fillMaxWidth()) }
            item { ExposedDropdownMenuBox(expanded = expandido, onExpandedChange = { expandido = it }) {
                OutlinedTextField(rancho, {}, readOnly = true, label = { Text("Rancho") }, modifier = Modifier.menuAnchor().fillMaxWidth())
                ExposedDropdownMenu(expanded = expandido, onDismissRequest = { expandido = false }) {
                    ranchos.forEach { nombre -> DropdownMenuItem(text = { Text(nombre) }, onClick = { rancho = nombre; expandido = false }) }
                }
            } }
            item { OutlinedTextField(mm, { mm = it }, label = { Text("Lluvia en milímetros") }, modifier = Modifier.fillMaxWidth()) }
            item { Button(onClick = {
                val valor = mm.toDoubleOrNull()
                if (valor != null && valor >= 0 && fecha.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
                    scope.launch {
                        val viejo = registros.firstOrNull { it.id == editarId }
                        if (viejo == null) dao.insertar(Lluvia(fecha = fecha, rancho = rancho, milimetros = valor))
                        else dao.actualizar(viejo.copy(fecha = fecha, rancho = rancho, milimetros = valor))
                        editarId = null; mm = ""; cargar()
                    }
                }
            }, modifier = Modifier.fillMaxWidth()) { Text(if (editarId == null) "Guardar registro" else "Actualizar registro") } }
            item { Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
                Text("Acumulado general: ${"%.1f".format(total)} mm", style = MaterialTheme.typography.titleMedium)
                Text("Acumulado del mes: ${"%.1f".format(mes)} mm", style = MaterialTheme.typography.titleMedium)
            } } }
            item { Button(onClick = { compartirReporte(context, registros) }, enabled = registros.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Generar imagen completa del reporte") } }
            item { Text("Historial", style = MaterialTheme.typography.titleLarge) }
            items(registros.size) { index ->
                val r = registros[index]
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                    Text("${r.fecha} · ${r.rancho}", style = MaterialTheme.typography.titleMedium)
                    Text("${r.milimetros} mm")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { fecha = r.fecha; rancho = r.rancho; mm = r.milimetros.toString(); editarId = r.id }) { Text("Editar") }
                        TextButton(onClick = { scope.launch { dao.eliminar(r); cargar() } }) { Text("Eliminar") }
                    }
                } }
            }
        }
    }
}
