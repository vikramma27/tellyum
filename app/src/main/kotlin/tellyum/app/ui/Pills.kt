package tellyum.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import tellyum.app.*
import tellyum.app.ai.*
import tellyum.app.data.*
import tellyum.core.*

/** Medicines taken regularly. */
@Composable fun PillsPage() { Paper(tr("Medicines", "மருந்துகள்")) { } }
@Composable fun PillEditPage(id: String?) { Paper(tr("Medicine", "மருந்து")) { } }
@Composable fun PillCard(day: Int) { }
