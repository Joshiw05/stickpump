package de.gymtracker.ui.common

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import de.gymtracker.LocalAppGraph

/** ViewModel des aktuellen Bildschirms, gebaut von [de.gymtracker.AppGraph]. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(): VM = viewModel(factory = LocalAppGraph.current.viewModels)
