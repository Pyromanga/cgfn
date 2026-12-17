package dev.flowtap.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

object RunLog {
    val lines = MutableStateFlow<List<String>>(emptyList())
    fun add(s: String) = lines.update { (it + s).takeLast(300) }
    fun clear() { lines.value = emptyList() }
}
