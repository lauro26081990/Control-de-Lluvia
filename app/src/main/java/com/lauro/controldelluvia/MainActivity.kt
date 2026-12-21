package com.lauro.controldelluvia

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.room.*
import kotlinx.coroutines.launch
import java.time.LocalDate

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
        fun obtener(context: android.content.Context): LluviaDb = INSTANCE ?: synchronized(this) {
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

@Composable
fun Pantalla(dao: LluviaDao) {
    val scope = rememberCoroutineScope()
    var fecha by remember { mutableStateOf(LocalDate.now().toString()) }
    var rancho by remember { mutableStateOf("Laguna Blanca") }
    var mm by remember { mutableStateOf("") }
    var registros by remember { mutableStateOf(listOf<Lluvia>()) }
    var editarId by remember { mutableStateOf<Int?>(null) }
    val ranchos = listOf("Laguna Blanca", "Pista", "Adelita", "Manolín", "Mata Larga")
    fun cargar() { scope.launch { registros = dao.todos() } }
    LaunchedEffect(Unit) { cargar() }
    val total = registros.sumOf { it.milimetros }
    val mes = registros.filter { it.fecha.startsWith(LocalDate.now().toString().take(7)) }.sumOf { it.milimetros }
    Scaffold(topBar = { TopAppBar(title = { Text("🌧 Control de Lluvia") }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text("Registro de precipitación", style = MaterialTheme.typography.titleLarge) }
            item { OutlinedTextField(fecha, { fecha = it }, label = { Text("Fecha (AAAA-MM-DD)") }, modifier = Modifier.fillMaxWidth()) }
            item { var expandido by remember { mutableStateOf(false) }; ExposedDropdownMenuBox(expanded = expandido, onExpandedChange = { expandido = it }) { OutlinedTextField(rancho, {}, readOnly = true, label = { Text("Rancho") }, modifier = Modifier.menuAnchor().fillMaxWidth()); ExposedDropdownMenu(expanded = expandido, onDismissRequest = { expandido = false }) { ranchos.forEach { nombre -> DropdownMenuItem(text = { Text(nombre) }, onClick = { rancho = nombre; expandido = false }) } } } }
            item { OutlinedTextField(mm, { mm = it }, label = { Text("Lluvia en milímetros") }, modifier = Modifier.fillMaxWidth()) }
            item { Button(onClick = { val valor = mm.toDoubleOrNull(); if (valor != null && valor >= 0 && fecha.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) { scope.launch { val viejo = registros.firstOrNull { it.id == editarId }; if (viejo == null) dao.insertar(Lluvia(fecha = fecha, rancho = rancho, milimetros = valor)) else dao.actualizar(viejo.copy(fecha = fecha, rancho = rancho, milimetros = valor)); editarId = null; mm = ""; cargar() } } }, modifier = Modifier.fillMaxWidth()) { Text(if (editarId == null) "Guardar registro" else "Actualizar registro") } }
            item { Text("Acumulado general: ${"%.1f".format(total)} mm", style = MaterialTheme.typography.titleMedium) }
            item { Text("Acumulado del mes: ${"%.1f".format(mes)} mm", style = MaterialTheme.typography.titleMedium) }
            item { Text("Historial", style = MaterialTheme.typography.titleLarge) }
            items(registros) { r -> Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) { Text("${r.fecha} · ${r.rancho}", style = MaterialTheme.typography.titleMedium); Text("${r.milimetros} mm"); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { TextButton(onClick = { fecha = r.fecha; rancho = r.rancho; mm = r.milimetros.toString(); editarId = r.id }) { Text("Editar") }; TextButton(onClick = { scope.launch { dao.eliminar(r); cargar() } }) { Text("Eliminar") } } } } }
        }
    }
}
