package dev.flowtap.ui

import androidx.compose.runtime.Composable

@Composable
fun AnalysesList(onOpen: (String) -> Unit) {}

@Composable
fun AnalysisScreen(id: String, onBack: () -> Unit, onEdit: (String) -> Unit) {}

@Composable
fun PasteAiDialog(onDismiss: () -> Unit, onCreated: (String) -> Unit) {}
