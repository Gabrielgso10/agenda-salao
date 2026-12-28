package br.com.salao.agenda.ui.components

import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Os dias depois de [ultimo] aparecem apagados e não podem ser escolhidos. */
@OptIn(ExperimentalMaterial3Api::class)
private class Ate(private val ultimo: LocalDate) : SelectableDates {
    override fun isSelectableDate(utcTimeMillis: Long) =
        !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isAfter(ultimo)

    override fun isSelectableYear(year: Int) = year <= ultimo.year
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EscolherData(inicial: LocalDate, ultimo: LocalDate? = null, aoEscolher: (LocalDate) -> Unit, aoFechar: () -> Unit) {
    val estado = rememberDatePickerState(
        initialSelectedDateMillis = inicial.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        selectableDates = remember(ultimo) { ultimo?.let(::Ate) ?: DatePickerDefaults.AllDates },
    )
    DatePickerDialog(
        onDismissRequest = aoFechar,
        confirmButton = {
            TextButton(onClick = {
                estado.selectedDateMillis?.let { aoEscolher(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                aoFechar()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = aoFechar) { Text("Cancelar") } },
    ) { DatePicker(state = estado) }
}
