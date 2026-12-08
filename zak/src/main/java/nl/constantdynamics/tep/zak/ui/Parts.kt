package nl.constantdynamics.tep.zak.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.constantdynamics.tep.ui.Styles
import nl.constantdynamics.tep.ui.Tep
import nl.constantdynamics.tep.ui.TepFonts
import nl.constantdynamics.tep.ui.TepTheme

/** Tep op zak's few extra colours, next to [Tep]. */
object Zak {
    val Card = Color(0xFF0F1015)
    val CardHi = Color(0xFF15161E)
    val Button = Color(0xFF2B3A55)
    val Gold = Styles.Sunrise.accent
}

/** Tep's dark theme with Outfit for headings and Inter for everything else. */
@Composable
fun ZakTheme(content: @Composable () -> Unit) {
    TepTheme {
        val b = Typography()
        val o = TepFonts.Outfit
        val i = TepFonts.Inter
        val type = Typography(
            displayLarge = b.displayLarge.copy(fontFamily = o), displayMedium = b.displayMedium.copy(fontFamily = o),
            displaySmall = b.displaySmall.copy(fontFamily = o), headlineLarge = b.headlineLarge.copy(fontFamily = o),
            headlineMedium = b.headlineMedium.copy(fontFamily = o), headlineSmall = b.headlineSmall.copy(fontFamily = o),
            titleLarge = b.titleLarge.copy(fontFamily = o), titleMedium = b.titleMedium.copy(fontFamily = i),
            titleSmall = b.titleSmall.copy(fontFamily = i), bodyLarge = b.bodyLarge.copy(fontFamily = i),
            bodyMedium = b.bodyMedium.copy(fontFamily = i), bodySmall = b.bodySmall.copy(fontFamily = i),
            labelLarge = b.labelLarge.copy(fontFamily = i, fontSize = 16.sp), labelMedium = b.labelMedium.copy(fontFamily = i),
            labelSmall = b.labelSmall.copy(fontFamily = i),
        )
        MaterialTheme(colorScheme = MaterialTheme.colorScheme, typography = type, content = content)
    }
}

/** A screen with a back arrow and a title; the content scrolls. */
@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit = {},
    scroll: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Tep.Bg)) {
        TopBar(title, onBack, actions)
        val body = Modifier.fillMaxWidth().weight(1f)
        Column(
            (if (scroll) body.verticalScroll(rememberScrollState()) else body).padding(horizontal = 20.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.size(52.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Terug", tint = Tep.Text)
            }
        } else {
            Spacer(Modifier.width(12.dp))
        }
        Text(
            title, color = Tep.Text, fontFamily = TepFonts.Outfit, fontWeight = FontWeight.Medium, fontSize = 24.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 4.dp),
        )
        actions()
    }
}

@Composable
fun Section(text: String) {
    Text(text, color = Tep.Blue, fontFamily = TepFonts.Outfit, fontWeight = FontWeight.Medium, fontSize = 18.sp, modifier = Modifier.padding(top = 16.dp))
}

@Composable
fun Body(text: String, color: Color = Tep.Text) {
    Text(text, color = color, fontSize = 16.sp, lineHeight = 23.sp)
}

@Composable
fun Hint(text: String, color: Color = Tep.Dim) {
    if (text.isNotEmpty()) Text(text, color = color, fontSize = 14.sp, lineHeight = 20.sp)
}

@Composable
fun ErrorText(text: String?) {
    if (!text.isNullOrEmpty()) Text(text, color = Tep.Red, fontSize = 15.sp, lineHeight = 21.sp)
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) {
    Button(
        onClick = onClick, enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = Zak.Button, contentColor = Tep.Text, disabledContainerColor = Zak.CardHi, disabledContentColor = Tep.Faint),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp).padding(end = 2.dp))
        if (icon != null) Spacer(Modifier.width(10.dp))
        Text(text, fontSize = 17.sp)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, color: Color = Tep.Text) {
    OutlinedButton(
        onClick = onClick, enabled = enabled, shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (enabled) Tep.Faint else Tep.Line),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color, disabledContentColor = Tep.Faint),
        modifier = modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        if (icon != null) Spacer(Modifier.width(10.dp))
        Text(text, fontSize = 16.sp)
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val m = modifier.fillMaxWidth().background(Zak.Card, RoundedCornerShape(18.dp))
    Column(
        (if (onClick != null) m.clickable(onClick = onClick) else m).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp), content = content,
    )
}

/** A big, calm entry on the home screen. */
@Composable
fun Entry(icon: ImageVector, tint: Color, title: String, sub: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Zak.Card, RoundedCornerShape(18.dp)).clickable(onClick = onClick)
            .heightIn(min = 76.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(46.dp).background(tint.copy(alpha = 0.16f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
        }
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(title, color = Tep.Text, fontFamily = TepFonts.Outfit, fontWeight = FontWeight.Medium, fontSize = 19.sp)
            if (!sub.isNullOrEmpty()) Text(sub, color = Tep.Dim, fontSize = 14.sp, lineHeight = 19.sp)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Tep.Faint)
    }
}

@Composable
fun Dot(color: Color, size: Int = 10) {
    Box(Modifier.size(size.dp).background(color, CircleShape))
}

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    minLines: Int = 1,
    visual: VisualTransformation = VisualTransformation.None,
    trailing: @Composable (() -> Unit)? = null,
    supporting: String? = null,
) {
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = singleLine, minLines = minLines,
        label = { Text(label) }, visualTransformation = visual, trailingIcon = trailing,
        supportingText = supporting?.let { { Text(it, color = Tep.Faint) } },
        textStyle = TextStyle(color = Tep.Text, fontSize = 17.sp, lineHeight = 24.sp, fontFamily = TepFonts.Inter),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Tep.Blue, unfocusedBorderColor = Tep.Faint, focusedLabelColor = Tep.Blue, unfocusedLabelColor = Tep.Dim,
            cursorColor = Tep.Text,
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun Confirm(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismiss: String = "Annuleer",
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Zak.CardHi,
        title = { Text(title, color = Tep.Text, fontFamily = TepFonts.Outfit) },
        text = { Text(text, color = Tep.Dim, fontSize = 15.sp, lineHeight = 21.sp) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = Tep.Red) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismiss, color = Tep.Text) } },
    )
}

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}
