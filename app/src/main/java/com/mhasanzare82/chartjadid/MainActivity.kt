package com.mhasanzare82.chartjadid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mhasanzare82.chartjadid.market.ProviderCatalog
import com.mhasanzare82.chartjadid.market.ProviderDefinition

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) { MarketSearchScreen() }
            }
        }
    }
}

@Composable
private fun MarketSearchScreen() {
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<ProviderDefinition?>(null) }
    val providers = ProviderCatalog.all.filter {
        query.isBlank() || it.title.contains(query, true) || it.id.contains(query, true)
    }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("جست‌وجوی بازار", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
            label = { Text("نماد، دارایی یا نام بروکر / صرافی") }, singleLine = true
        )
        Text("منابع تعریف‌شده: ۹")
        if (selected != null) {
            Text(selected!!.title, style = MaterialTheme.typography.titleLarge)
            Text(selected!!.notes)
            Text("اتصال API و نمایش داده‌های واقعی این منبع در مرحله بعدی تکمیل می‌شود.")
            Text("بازگشت به فهرست", modifier = Modifier.clickable { selected = null })
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(providers, key = { it.id }) { provider ->
                    Column(Modifier.fillMaxWidth().clickable { selected = provider }.padding(vertical = 8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(provider.title, style = MaterialTheme.typography.titleMedium)
                            Text(provider.kind)
                        }
                        Text(provider.supportedMarkets.joinToString(" · ") { it.name })
                        Text(if (provider.authenticationRequired) "نیازمند احراز هویت" else "API عمومی بازار")
                        Divider(Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
    }
}
