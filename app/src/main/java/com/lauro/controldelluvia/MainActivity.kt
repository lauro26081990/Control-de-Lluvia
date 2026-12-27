package com.lauro.controldelluvia

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.time.temporal.ChronoUnit
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import java.util.zip.ZipOutputStream
import java.util.zip.ZipInputStream
import java.util.zip.ZipEntry
import org.json.JSONObject
import org.json.JSONArray
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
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
    @Query("DELETE FROM lluvias") suspend fun borrarTodo()
    @Insert suspend fun insertarVarios(registros: List<Lluvia>)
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
    val colores = listOf(
        android.graphics.Color.rgb(35, 126, 84),
        android.graphics.Color.rgb(55, 145, 190),
        android.graphics.Color.rgb(232, 169, 65),
        android.graphics.Color.rgb(125, 94, 166),
        android.graphics.Color.rgb(210, 105, 75)
    )
    val ancho = 1800
    val alto = 1500
    val bitmap = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val fondo = android.graphics.Color.rgb(246, 249, 247)
    val verde = android.graphics.Color.rgb(20, 83, 57)
    val texto = android.graphics.Color.rgb(39, 58, 49)
    val gris = android.graphics.Color.rgb(225, 233, 228)
    canvas.drawColor(fondo)

    fun caja(x: Float, y: Float, w: Float, h: Float, color: Int, radio: Float = 22f) {
        p.color = color
        p.style = Paint.Style.FILL
        canvas.drawRoundRect(RectF(x, y, x + w, y + h), radio, radio, p)
    }
    fun escribir(s: String, x: Float, y: Float, tam: Float, color: Int = texto, negrita: Boolean = false) {
        p.color = color
        p.textSize = tam
        p.typeface = if (negrita) android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
                     else android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
        canvas.drawText(s, x, y, p)
    }
    fun mm(v: Double) = String.format(Locale.getDefault(), "%.1f mm", v)

    p.color = verde
    canvas.drawRect(0f, 0f, ancho.toFloat(), 205f, p)
    escribir("REPORTE DE LLUVIA", 65f, 91f, 64f, android.graphics.Color.WHITE, true)
    escribir("Control de Precipitación por Rancho", 68f, 147f, 31f, android.graphics.Color.WHITE)
    val desde = registros.minOfOrNull { it.fecha } ?: "Sin registros"
    val hasta = registros.maxOfOrNull { it.fecha } ?: "Sin registros"
    escribir("PERIODO: " + desde + " AL " + hasta, 1190f, 125f, 27f, android.graphics.Color.WHITE, true)

    val total = registros.sumOf { it.milimetros }
    val totalPromedioRancho = ranchos.sumOf { nombre -> registros.filter { it.rancho == nombre }.sumOf { it.milimetros } } / ranchos.size.toDouble()
    val hoyFecha = LocalDate.now()
    val hoy = hoyFecha.toString()
    val inicioAnual = hoyFecha.withDayOfYear(1).toString()
    val anualPromedioRancho = ranchos.sumOf { nombre ->
        registros.filter { it.rancho == nombre && it.fecha >= inicioAnual && it.fecha <= hoy }.sumOf { it.milimetros }
    } / ranchos.size.toDouble()
    val totalHoy = registros.filter { it.fecha == hoy }.sumOf { it.milimetros }
    val dias = registros.map { it.fecha }.distinct().size.coerceAtLeast(1)
    val promedio = total / dias
    val kpis = listOf(
        Triple("PROMEDIO DEL PERIODO / RANCHO", mm(totalPromedioRancho), android.graphics.Color.rgb(226, 241, 232)),
        Triple("PROMEDIO ANUAL / RANCHO", mm(anualPromedioRancho), android.graphics.Color.rgb(224, 237, 249)),
        Triple("ACUMULADO DEL DIA", mm(totalHoy), android.graphics.Color.rgb(229, 240, 247)),
        Triple("PROMEDIO POR DIA CON REGISTRO", mm(promedio), android.graphics.Color.rgb(248, 239, 220))
    )
    val kx = listOf(65f, 485f, 905f, 1325f)
    kpis.forEachIndexed { i, item ->
        caja(kx[i], 235f, 395f, 145f, item.third)
        escribir(item.first, kx[i] + 18f, 282f, 19f, texto, true)
        escribir(item.second, kx[i] + 18f, 345f, 43f, verde, true)
    }

    val valores = ranchos.map { nombre -> nombre to registros.filter { it.rancho == nombre }.sumOf { it.milimetros } }
    val lluviaHoy = ranchos.map { nombre -> nombre to registros.filter { it.fecha == hoy && it.rancho == nombre }.sumOf { it.milimetros } }
    caja(65f, 395f, 1670f, 125f, android.graphics.Color.WHITE)
    escribir("LLUVIA DE HOY POR RANCHO", 90f, 435f, 25f, verde, true)
    val anchoCol = 320f
    lluviaHoy.forEachIndexed { i, par ->
        val x = 90f + i * anchoCol
        escribir(par.first, x, 475f, 18f, texto, true)
        escribir(mm(par.second), x, 505f, 23f, verde, true)
    }
    escribir("TOTAL: " + mm(totalHoy), 1450f, 435f, 22f, verde, true)
    caja(65f, 545f, 790f, 700f, android.graphics.Color.WHITE)
    escribir("LLUVIA ACUMULADA POR RANCHO", 95f, 600f, 30f, verde, true)
    escribir("RANCHO", 100f, 655f, 21f, android.graphics.Color.DKGRAY, true)
    escribir("MILIMETROS", 540f, 655f, 21f, android.graphics.Color.DKGRAY, true)
    escribir("% TOTAL", 715f, 655f, 21f, android.graphics.Color.DKGRAY, true)
    p.color = gris
    var yy = 725f
    valores.forEachIndexed { i, par ->
        val porcentaje = if (total > 0.0) par.second * 100.0 / total else 0.0
        p.color = colores[i]
        canvas.drawCircle(108f, yy - 9f, 10f, p)
        escribir(par.first, 130f, yy, 23f)
        escribir(mm(par.second), 540f, yy, 22f)
        escribir(String.format(Locale.getDefault(), "%.1f%%", porcentaje), 715f, yy, 22f)
        yy += 91f
    }
    p.color = gris
    p.color = android.graphics.Color.LTGRAY
    canvas.drawLine(95f, 1150f, 820f, 1150f, p)
    escribir("TOTAL", 130f, 1195f, 24f, verde, true)
    escribir(mm(total), 540f, 1195f, 23f, verde, true)
    escribir(if (total > 0) "100.0%" else "0.0%", 715f, 1195f, 23f, verde, true)

    caja(885f, 545f, 850f, 700f, android.graphics.Color.WHITE)
    escribir("DISTRIBUCION DE LLUVIA", 920f, 600f, 30f, verde, true)
    val cx = 1090f
    val cy = 825f
    val radio = 155f
    var angulo = -90f
    valores.forEachIndexed { i, par ->
        if (total > 0.0 && par.second > 0.0) {
            val barrido = (par.second / total * 360.0).toFloat()
            p.color = colores[i]
            p.style = Paint.Style.FILL
            canvas.drawArc(RectF(cx - radio, cy - radio, cx + radio, cy + radio), angulo, barrido, true, p)
            angulo += barrido
        }
    }
    // Porcentajes dentro de cada porción de la gráfica circular.
    if (total > 0.0) {
        var inicioEtiqueta = -90.0
        valores.forEachIndexed { _, par ->
            if (par.second > 0.0) {
                val barrido = par.second / total * 360.0
                val centro = Math.toRadians(inicioEtiqueta + barrido / 2.0)
                val etiquetaRadio = radio * 0.59f
                val tx = cx + kotlin.math.cos(centro).toFloat() * etiquetaRadio
                val ty = cy + kotlin.math.sin(centro).toFloat() * etiquetaRadio
                val pct = par.second * 100.0 / total
                val etiqueta = String.format(Locale.getDefault(), "%.1f%%", pct)
                p.textAlign = Paint.Align.CENTER
                p.textSize = 25f
                p.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 5f
                p.color = android.graphics.Color.BLACK
                canvas.drawText(etiqueta, tx, ty + 9f, p)
                p.style = Paint.Style.FILL
                p.color = android.graphics.Color.WHITE
                canvas.drawText(etiqueta, tx, ty + 9f, p)
                inicioEtiqueta += barrido
            }
        }
        p.textAlign = Paint.Align.LEFT
    }
    // La leyenda lateral muestra solamente los nombres de los ranchos.
    valores.forEachIndexed { i, par ->
        val ly = 720f + i * 58f
        p.color = colores[i]
        canvas.drawRoundRect(RectF(1280f, ly - 17f, 1307f, ly + 10f), 6f, 6f, p)
        escribir(par.first, 1455f, ly + 3f, 18f)
    }

    escribir("COMPARATIVO DE MILIMETROS POR RANCHO", 920f, 1035f, 23f, verde, true)
    val baseY = 1185f
    val maxValor = valores.maxOfOrNull { it.second }?.coerceAtLeast(1.0) ?: 1.0
    valores.forEachIndexed { i, par ->
        val x = 960f + i * 150f
        val altoBarra = (par.second / maxValor * 105.0).toFloat()
        p.color = colores[i]
        canvas.drawRoundRect(RectF(x, baseY - altoBarra, x + 72f, baseY), 9f, 9f, p)
        escribir(String.format(Locale.getDefault(), "%.1f", par.second), x - 2f, baseY - altoBarra - 10f, 15f, texto, true)
        val etiqueta = listOf("Laguna", "Pista", "Adelita", "Manolin", "Mata Larga")[i]
        escribir(etiqueta, x - 10f, 1215f, 15f, texto)
    }

    caja(65f, 1275f, 1670f, 145f, verde)
    escribir("RESUMEN DEL PERIODO", 95f, 1330f, 25f, android.graphics.Color.WHITE, true)
    escribir("Se registraron " + registros.size + " capturas en " + dias + " dias. Acumulado total: " + mm(total) + ".", 95f, 1383f, 27f, android.graphics.Color.WHITE)
    escribir("CONTROL DE LLUVIA", 1400f, 1455f, 17f, verde, true)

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


private fun crearRespaldo(context: Context, uri: Uri, lista: List<Lluvia>) {
    val datos = JSONArray()
    lista.forEach { datos.put(JSONObject().put("fecha", it.fecha).put("rancho", it.rancho).put("milimetros", it.milimetros)) }
    val raiz = JSONObject().put("version", 1).put("registros", datos)
    context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(raiz.toString(2)) } ?: error("No se pudo guardar")
}
private fun leerRespaldo(context: Context, uri: Uri): List<Lluvia> {
    val texto = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: error("No se pudo abrir")
    val array = JSONObject(texto).getJSONArray("registros")
    return (0 until array.length()).map { i ->
        val o = array.getJSONObject(i)
        val fecha = o.getString("fecha")
        val rancho = o.getString("rancho")
        val mm = o.getDouble("milimetros")
        require(fecha.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && rancho.isNotBlank() && mm >= 0.0)
        Lluvia(fecha = fecha, rancho = rancho, milimetros = mm)
    }
}
private fun exportarExcel(context: Context, uri: Uri, lista: List<Lluvia>) {
    val ranchos = listOf("Laguna Blanca", "Pista", "Adelita", "Manolín", "Mata Larga")
    fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    fun txt(ref: String, value: String) = "<c r=\"$ref\" t=\"inlineStr\"><is><t>${esc(value)}</t></is></c>"
    fun num(ref: String, value: Double) = "<c r=\"$ref\"><v>$value</v></c>"
    val total = lista.sumOf { it.milimetros }
    val filas = mutableListOf<String>()
    filas.add("<row r=\"1\">${txt("A1", "REPORTE DE LLUVIA")}</row>")
    filas.add("<row r=\"2\">${txt("A2", "Periodo")}${txt("B2", (lista.minOfOrNull { it.fecha } ?: "") + " al " + (lista.maxOfOrNull { it.fecha } ?: ""))}</row>")
    filas.add("<row r=\"3\">${txt("A3", "Rancho")}${txt("B3", "Milímetros")}${txt("C3", "% del total")}</row>")
    ranchos.forEachIndexed { i, nombre ->
        val row = i + 4
        val valor = lista.filter { it.rancho == nombre }.sumOf { it.milimetros }
        filas.add("<row r=\"$row\">${txt("A$row", nombre)}${num("B$row", valor)}${num("C$row", if (total > 0) valor * 100.0 / total else 0.0)}</row>")
    }
    filas.add("<row r=\"9\">${txt("A9", "TOTAL")}${num("B9", total)}${num("C9", if (total > 0) 100.0 else 0.0)}</row>")
    filas.add("<row r=\"11\">${txt("A11", "Fecha")}${txt("B11", "Rancho")}${txt("C11", "Milímetros")}</row>")
    lista.sortedWith(compareBy<Lluvia> { it.fecha }.thenBy { it.rancho }).forEachIndexed { i, r ->
        val row = i + 12
        filas.add("<row r=\"$row\">${txt("A$row", r.fecha)}${txt("B$row", r.rancho)}${num("C$row", r.milimetros)}</row>")
    }
    val sheet = "<?xml version=\"1.0\"?><worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><cols><col min=\"1\" max=\"1\" width=\"24\"/><col min=\"2\" max=\"2\" width=\"22\"/><col min=\"3\" max=\"3\" width=\"18\"/></cols><sheetData>${filas.joinToString("")}</sheetData></worksheet>"
    val output = context.contentResolver.openOutputStream(uri) ?: error("No se pudo crear Excel")
    ZipOutputStream(output).use { zip ->
        fun put(name: String, value: String) { zip.putNextEntry(ZipEntry(name)); zip.write(value.toByteArray(Charsets.UTF_8)); zip.closeEntry() }
        put("[Content_Types].xml", "<?xml version=\"1.0\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/></Types>")
        put("_rels/.rels", "<?xml version=\"1.0\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")
        put("xl/workbook.xml", "<?xml version=\"1.0\"?><workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets><sheet name=\"Reporte\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>")
        put("xl/_rels/workbook.xml.rels", "<?xml version=\"1.0\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/></Relationships>")
        put("xl/worksheets/sheet1.xml", sheet)
    }
}


private data class ResultadoExcel(val registros: List<Lluvia>, val errores: List<String>)

private fun leerCeldasXml(xml: String, shared: List<String>): List<Map<Int, String>> {
    val parser = Xml.newPullParser()
    parser.setInput(StringReader(xml))
    val filas = mutableListOf<Map<Int, String>>()
    var fila: MutableMap<Int, String>? = null
    var indiceColumna = -1
    var tipo = ""
    var valor = ""
    var dentroCelda = false
    var leyendoValor = false
    var leyendoTexto = false
    fun columna(ref: String): Int {
        val letras = ref.takeWhile { it.isLetter() }.uppercase(Locale.ROOT)
        var n = 0
        letras.forEach { n = n * 26 + (it - 'A' + 1) }
        return n - 1
    }
    var evento = parser.eventType
    while (evento != XmlPullParser.END_DOCUMENT) {
        when (evento) {
            XmlPullParser.START_TAG -> when (parser.name) {
                "row" -> fila = mutableMapOf()
                "c" -> { dentroCelda = true; tipo = parser.getAttributeValue(null, "t") ?: ""; indiceColumna = columna(parser.getAttributeValue(null, "r") ?: "A1"); valor = "" }
                "v" -> leyendoValor = true
                "t" -> if (dentroCelda) leyendoTexto = true
            }
            XmlPullParser.TEXT -> if (leyendoValor || leyendoTexto) valor += parser.text
            XmlPullParser.END_TAG -> when (parser.name) {
                "v" -> leyendoValor = false
                "t" -> leyendoTexto = false
                "c" -> {
                    val dato = if (tipo == "s") shared.getOrNull(valor.toIntOrNull() ?: -1).orEmpty() else valor
                    fila?.set(indiceColumna, dato)
                    dentroCelda = false
                }
                "row" -> { fila?.let { filas.add(it) }; fila = null }
            }
        }
        evento = parser.next()
    }
    return filas
}

private fun analizarExcel(context: Context, uri: Uri): ResultadoExcel {
    val archivos = mutableMapOf<String, ByteArray>()
    val entrada = context.contentResolver.openInputStream(uri) ?: error("No se pudo abrir el archivo.")
    ZipInputStream(entrada).use { zip ->
        var e = zip.nextEntry
        while (e != null) {
            if (!e.isDirectory) {
                val out = ByteArrayOutputStream()
                zip.copyTo(out)
                archivos[e.name] = out.toByteArray()
            }
            zip.closeEntry()
            e = zip.nextEntry
        }
    }
    val hoja = archivos["xl/worksheets/sheet1.xml"]?.toString(Charsets.UTF_8)
        ?: error("No encontré la primera hoja de Excel.")
    val compartidas = archivos["xl/sharedStrings.xml"]?.toString(Charsets.UTF_8)?.let { xml ->
        val p = Xml.newPullParser(); p.setInput(StringReader(xml))
        val lista = mutableListOf<String>(); var dentro = false; var texto = ""
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> if (p.name == "si") { dentro = true; texto = "" }
                    else if (p.name == "t" && dentro) { /* texto se recoge abajo */ }
                XmlPullParser.TEXT -> if (dentro) texto += p.text
                XmlPullParser.END_TAG -> if (p.name == "si") { lista.add(texto); dentro = false }
            }
            ev = p.next()
        }
        lista
    } ?: emptyList()
    val filas = leerCeldasXml(hoja, compartidas)
    if (filas.isEmpty()) error("El Excel no contiene filas.")
    val encabezadoIndex = filas.indexOfFirst { fila ->
        val h = fila.values.map { it.trim().lowercase(Locale.ROOT) }.toSet()
        h.any { it == "fecha" || it == "date" } &&
            h.any { it == "rancho" || it == "campo" || it == "finca" } &&
            h.any { it == "milímetros" || it == "milimetros" || it == "mm" || it == "lluvia" }
    }
    if (encabezadoIndex < 0) error("No encontré los encabezados Fecha, Rancho y Milímetros.")
    val encabezados = filas[encabezadoIndex].mapValues { it.value.trim().lowercase(Locale.ROOT) }
    fun buscar(vararg nombres: String) = encabezados.entries.firstOrNull { it.value in nombres }?.key
    val cFecha = buscar("fecha", "date") ?: error("Falta la columna Fecha.")
    val cRancho = buscar("rancho", "campo", "finca") ?: error("Falta la columna Rancho.")
    val cMm = buscar("milímetros", "milimetros", "mm", "lluvia") ?: error("Falta la columna Milímetros.")
    val ranchos = listOf("Laguna Blanca", "Pista", "Adelita", "Manolín", "Mata Larga")
    val validos = mutableListOf<Lluvia>()
    val errores = mutableListOf<String>()
    filas.drop(encabezadoIndex + 1).forEachIndexed { i, row ->
        val f = row[cFecha].orEmpty().trim()
        val r = row[cRancho].orEmpty().trim()
        val raw = row[cMm].orEmpty().trim().replace(",", ".")
        val fecha = runCatching {
            if (f.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) LocalDate.parse(f)
            else {
                val serial = f.toDouble()
                LocalDate.of(1899, 12, 30).plusDays(serial.toLong())
            }
        }.getOrNull()
        val nombre = ranchos.firstOrNull { it.equals(r, true) }
        val valor = raw.toDoubleOrNull()
        if (fecha == null || nombre == null || valor == null || !valor.isFinite() || valor < 0) {
            if (f.isNotBlank() || r.isNotBlank() || raw.isNotBlank()) errores.add("Fila ${i + 2}: revisa fecha, rancho y milímetros.")
        } else validos.add(Lluvia(fecha = fecha.toString(), rancho = nombre, milimetros = valor))
    }
    return ResultadoExcel(validos, errores)
}

@Composable
private fun GraficaAnualLluvia(registros: List<Lluvia>, ranchos: List<String>) {
    val hoy = LocalDate.now()
    val inicio = hoy.withDayOfYear(1)
    val datos = (1..12).map { mes ->
        val limite = if (mes == hoy.monthValue) hoy else hoy.withMonth(mes).withDayOfMonth(1).let { if (mes < hoy.monthValue) it.withDayOfMonth(it.lengthOfMonth()) else it }
        if (mes > hoy.monthValue) 0.0 else {
            val suma = ranchos.sumOf { nombre ->
                registros.filter { it.rancho == nombre && runCatching { val d = LocalDate.parse(it.fecha); !d.isBefore(inicio) && !d.isAfter(limite) }.getOrDefault(false) }.sumOf { it.milimetros }
            }
            suma / ranchos.size.coerceAtLeast(1)
        }
    }
    val maximo = (datos.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Evolución anual · promedio por rancho", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("Acumulado mensual progresivo en milímetros · ${hoy.year}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ComposeCanvas(Modifier.fillMaxWidth().height(190.dp).padding(top = 12.dp)) {
                val left = 12.dp.toPx(); val right = size.width - 8.dp.toPx()
                val top = 12.dp.toPx(); val bottom = size.height - 26.dp.toPx()
                val ancho = right - left; val alto = bottom - top
                val puntos = datos.mapIndexed { i, v ->
                    androidx.compose.ui.geometry.Offset(left + ancho * i / 11f, bottom - (v / maximo).toFloat() * alto)
                }
                val grid = Color(0xFFE2EAE5)
                for (i in 0..3) {
                    val y = top + alto * i / 3f
                    drawLine(grid, androidx.compose.ui.geometry.Offset(left, y), androidx.compose.ui.geometry.Offset(right, y), 1.dp.toPx())
                }
                if (puntos.size > 1) {
                    for (i in 0 until puntos.lastIndex) drawLine(Color(0xFF176B45), puntos[i], puntos[i + 1], 3.dp.toPx())
                    puntos.forEach { drawCircle(Color(0xFF176B45), 4.dp.toPx(), it) }
                }
                val etiquetas = listOf("E","F","M","A","M","J","J","A","S","O","N","D")
                val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.DKGRAY; textSize = 10.dp.toPx(); textAlign = android.graphics.Paint.Align.CENTER }
                drawContext.canvas.nativeCanvas.let { c -> etiquetas.forEachIndexed { i, t -> c.drawText(t, puntos[i].x, size.height - 4.dp.toPx(), p) } }
            }
            Text("Promedio anual por rancho: ${"%.1f".format(ranchos.sumOf { nombre -> registros.filter { it.rancho == nombre && it.fecha >= inicio.toString() && it.fecha <= hoy.toString() }.sumOf { it.milimetros } } / ranchos.size.coerceAtLeast(1))} mm",
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

private suspend fun importarDatosDiciembre2026(dao: LluviaDao): Int {
    val datos = listOf(
        listOf(4.0, 9.0, 7.0, 8.0, 7.0),
        listOf(0.0, 0.0, 0.0, 0.0, 0.0),
        listOf(1.0, 2.0, 2.0, 3.0, 5.0),
        listOf(0.0, 0.0, 0.0, 0.0, 0.0),
        listOf(0.0, 0.0, 0.0, 0.0, 0.0),
        listOf(0.0, 0.0, 0.0, 0.0, 0.0),
        listOf(0.0, 0.0, 0.0, 0.0, 0.0),
        listOf(0.0, 0.0, 0.0, 0.0, 0.0),
        listOf(0.0, 0.0, 0.0, 0.0, 0.0),
        listOf(0.0, 0.0, 0.0, 0.0, 0.0),
        listOf(0.5, 8.0, 11.0, 14.0, 7.0),
        listOf(2.0, 2.0, 0.0, 0.0, 0.0),
        listOf(0.0, 6.0, 0.0, 0.0, 0.0),
        listOf(0.0, 0.0, 0.0, 0.0, 0.0),
        listOf(0.0, 0.0, 0.0, 0.0, 0.0),
        listOf(70.0, 58.0, 62.0, 70.0, 60.0),
        listOf(1.0, 0.0, 0.0, 2.0, 1.0),
        listOf(11.0, 13.0, 13.0, 15.0, 18.0),
        listOf(1.0, 1.0, 1.0, 5.0, 2.0),
        listOf(0.0, 0.0, 0.0, 0.0, 0.0),
        listOf(1.0, 0.0, 0.0, 0.0, 1.0)
    )
    val ranchos = listOf("Laguna Blanca", "Pista", "Adelita", "Mata Larga", "Manolín")
    val existentes = dao.todos().map { it.fecha + "|" + it.rancho }.toSet()
    val nuevos = mutableListOf<Lluvia>()
    datos.forEachIndexed { indice, valores ->
        val fecha = LocalDate.of(2026, 12, indice + 1).toString()
        ranchos.forEachIndexed { posicion, nombre ->
            if ((fecha + "|" + nombre) !in existentes) {
                nuevos.add(Lluvia(fecha = fecha, rancho = nombre, milimetros = valores[posicion]))
            }
        }
    }
    if (nuevos.isNotEmpty()) dao.insertarVarios(nuevos)
    return nuevos.size
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalendarDateField(label: String, value: String, onValueChange: (String) -> Unit) {
    var mostrar by remember { mutableStateOf(false) }
    val initialMillis = remember(value) {
        runCatching {
            val d = LocalDate.parse(value)
            d.atStartOfDay(java.time.ZoneId.of("UTC")).toInstant().toEpochMilli()
        }.getOrNull()
    }
    val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    OutlinedButton(onClick = { mostrar = true }, modifier = Modifier.fillMaxWidth()) {
        Text("$label: $value  📅")
    }
    if (mostrar) {
        DatePickerDialog(
            onDismissRequest = { mostrar = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        onValueChange(java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString())
                    }
                    mostrar = false
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { mostrar = false }) { Text("Cancelar") } }
        ) { DatePicker(state = state) }
    }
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
    var desde by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1).toString()) }
    var hasta by remember { mutableStateOf(LocalDate.now().toString()) }
    var filtroActivo by remember { mutableStateOf(true) }
    var expandido by remember { mutableStateOf(false) }
    val ranchos = listOf("Laguna Blanca", "Pista", "Adelita", "Manolín", "Mata Larga")
    var datosRestaurar by remember { mutableStateOf<List<Lluvia>>(emptyList()) }
    var confirmarRestaurar by remember { mutableStateOf(false) }
    var avisoHerramientas by remember { mutableStateOf<String?>(null) }
    fun cargar() { scope.launch { registros = dao.todos() } }
    LaunchedEffect(Unit) { cargar() }
    val total = ranchos.sumOf { nombre -> registros.filter { it.rancho == nombre }.sumOf { it.milimetros } } / ranchos.size.toDouble()
    val mes = registros.filter { it.fecha.startsWith(LocalDate.now().toString().take(7)) }.sumOf { it.milimetros }
    val acumuladoPeriodo = ranchos.sumOf { nombre -> registros.filter { it.rancho == nombre && (!filtroActivo || (it.fecha >= desde && it.fecha <= hasta)) }.sumOf { it.milimetros } } / ranchos.size.toDouble()
    val acumuladoAnual = ranchos.sumOf { nombre -> registros.filter { it.rancho == nombre && it.fecha >= LocalDate.now().withDayOfYear(1).toString() && it.fecha <= LocalDate.now().toString() }.sumOf { it.milimetros } } / ranchos.size.toDouble()
    val registrosFiltrados = if (filtroActivo && desde.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && hasta.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && desde <= hasta) registros.filter { it.fecha >= desde && it.fecha <= hasta } else registros
    val respaldoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> if (uri != null) runCatching { crearRespaldo(context, uri, registros) }.onSuccess { avisoHerramientas = "Copia de seguridad guardada." }.onFailure { avisoHerramientas = "Error al guardar: ${it.message}" } }
    val excelLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri -> if (uri != null) runCatching { exportarExcel(context, uri, registrosFiltrados) }.onSuccess { avisoHerramientas = "Excel exportado correctamente." }.onFailure { avisoHerramientas = "Error al exportar: ${it.message}" } }
    var excelPendiente by remember { mutableStateOf<ResultadoExcel?>(null) }
    val importarExcelLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) runCatching { analizarExcel(context, uri) }.onSuccess { excelPendiente = it }.onFailure { avisoHerramientas = "No se pudo leer el Excel: ${it.message}" } }
    val restaurarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) runCatching { leerRespaldo(context, uri) }.onSuccess { datosRestaurar = it; confirmarRestaurar = true }.onFailure { avisoHerramientas = "No se pudo leer la copia: ${it.message}" } }
    Scaffold(topBar = { TopAppBar(title = { Text("🌧 Control de Lluvia") }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text("Registro de precipitación", style = MaterialTheme.typography.titleLarge) }
            item { CalendarDateField("Fecha de captura", fecha) { fecha = it } }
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
                Text("Acumulado general (promedio por rancho): ${"%.1f".format(total)} mm", style = MaterialTheme.typography.titleMedium)
                Text("Acumulado del mes: ${"%.1f".format(mes)} mm", style = MaterialTheme.typography.titleMedium)
                Text("Acumulado del periodo (promedio por rancho): ${"%.1f".format(acumuladoPeriodo)} mm", style = MaterialTheme.typography.titleMedium)
                Text("Acumulado anual (promedio por rancho): ${"%.1f".format(acumuladoAnual)} mm", style = MaterialTheme.typography.titleMedium)
            } } }
            item { GraficaAnualLluvia(registros, ranchos) }
            item { Text("Copia de seguridad y exportación", style = MaterialTheme.typography.titleLarge) }
            item { OutlinedButton(onClick = { scope.launch { runCatching { importarDatosDiciembre2026(dao) }.onSuccess { cantidad -> avisoHerramientas = if (cantidad > 0) "Se agregaron " + cantidad + " registros de diciembre de 2026. Los datos existentes se conservaron." else "Esos registros ya estaban cargados; no se duplicó ni se borró nada."; cargar() }.onFailure { avisoHerramientas = "No se pudieron cargar los datos: " + it.message } } }, modifier = Modifier.fillMaxWidth()) { Text("Cargar pluviómetro de diciembre 2026") } }
            item { Button(onClick = { respaldoLauncher.launch("control_lluvia_respaldo.json") }, modifier = Modifier.fillMaxWidth()) { Text("Crear copia de seguridad") } }
            item { OutlinedButton(onClick = { importarExcelLauncher.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/vnd.ms-excel", "*/*")) }, modifier = Modifier.fillMaxWidth()) { Text("Importar registros desde Excel (.xlsx)") } }
            item { Text("Columnas requeridas: Fecha, Rancho y Milímetros. También puedes importar el Excel exportado por esta aplicación.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            item { OutlinedButton(onClick = { restaurarLauncher.launch(arrayOf("application/json", "text/json", "*/*")) }, modifier = Modifier.fillMaxWidth()) { Text("Restaurar copia de seguridad") } }
            item { OutlinedButton(onClick = { excelLauncher.launch("reporte_lluvia.xlsx") }, enabled = registrosFiltrados.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Exportar reporte a Excel (.xlsx)") } }
            item { Text("Filtrar reporte", style = MaterialTheme.typography.titleLarge) }
            item { CalendarDateField("Desde", desde) { desde = it } }
            item { CalendarDateField("Hasta", hasta) { hasta = it } }
            item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { desde = LocalDate.now().toString(); hasta = desde; filtroActivo = true }, modifier = Modifier.weight(1f)) { Text("Hoy") }
                OutlinedButton(onClick = { desde = LocalDate.now().with(java.time.DayOfWeek.MONDAY).toString(); hasta = LocalDate.now().toString(); filtroActivo = true }, modifier = Modifier.weight(1f)) { Text("Esta semana") }
                OutlinedButton(onClick = { desde = LocalDate.now().withDayOfMonth(1).toString(); hasta = LocalDate.now().toString(); filtroActivo = true }, modifier = Modifier.weight(1f)) { Text("Este mes") }
            } }
            item { Text("Registros en el periodo: ${registrosFiltrados.size}", style = MaterialTheme.typography.bodyMedium) }
            item { Button(onClick = { compartirReporte(context, registrosFiltrados) }, enabled = registrosFiltrados.isNotEmpty() && desde <= hasta, modifier = Modifier.fillMaxWidth()) { Text("Generar imagen del periodo seleccionado") } }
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
        val previoExcel = excelPendiente
        if (previoExcel != null) {
            val existentes = registros.map { it.fecha + "|" + it.rancho }.toSet()
            val unicos = previoExcel.registros.distinctBy { it.fecha + "|" + it.rancho }
            val nuevos = unicos.filter { (it.fecha + "|" + it.rancho) !in existentes }
            AlertDialog(
                onDismissRequest = { excelPendiente = null },
                title = { Text("Vista previa de Excel") },
                text = {
                    Column {
                        Text("Registros válidos: ${previoExcel.registros.size}")
                        Text("Nuevos para agregar: ${nuevos.size}")
                        Text("Duplicados omitidos: ${previoExcel.registros.size - nuevos.size}")
                        Text("Filas con errores: ${previoExcel.errores.size}")
                        previoExcel.registros.take(5).forEach { registro ->
                            Text("${registro.fecha} · ${registro.rancho} · ${registro.milimetros} mm")
                        }
                        if (previoExcel.errores.isNotEmpty()) {
                            Text(previoExcel.errores.take(3).joinToString("\\n"))
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        excelPendiente = null
                        scope.launch {
                            runCatching {
                                if (nuevos.isNotEmpty()) dao.insertarVarios(nuevos)
                                cargar()
                            }.onSuccess {
                                avisoHerramientas = "Importación terminada: ${nuevos.size} registros agregados; los duplicados se omitieron."
                            }.onFailure {
                                avisoHerramientas = "Error al importar: ${it.message}"
                            }
                        }
                    }) { Text("Importar") }
                },
                dismissButton = {
                    TextButton(onClick = { excelPendiente = null }) { Text("Cancelar") }
                }
            )
        }
        if (confirmarRestaurar) {
            AlertDialog(onDismissRequest = { confirmarRestaurar = false }, title = { Text("Restaurar copia de seguridad") }, text = { Text("Se reemplazarán los registros actuales por ${datosRestaurar.size} registros. Crea primero una copia de seguridad de los datos actuales.") }, confirmButton = {
                TextButton(onClick = { confirmarRestaurar = false; scope.launch { runCatching { dao.borrarTodo(); if (datosRestaurar.isNotEmpty()) dao.insertarVarios(datosRestaurar); cargar() }.onSuccess { avisoHerramientas = "Copia restaurada correctamente." }.onFailure { avisoHerramientas = "Error al restaurar: ${it.message}" } } }) { Text("Restaurar") }
            }, dismissButton = { TextButton(onClick = { confirmarRestaurar = false }) { Text("Cancelar") } })
        }
        avisoHerramientas?.let { mensaje -> AlertDialog(onDismissRequest = { avisoHerramientas = null }, title = { Text("Control de Lluvia") }, text = { Text(mensaje) }, confirmButton = { TextButton(onClick = { avisoHerramientas = null }) { Text("Aceptar") } }) }
    }
}
