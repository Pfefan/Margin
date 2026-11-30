package app.margin.core.design.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import app.margin.core.design.theme.MarginTheme
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.Spacing
import app.margin.core.design.theme.TypeRamp

@Composable
fun LabeledTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    masked: Boolean = false,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    placeholder: String? = null,
    helperText: String? = null,
    errorText: String? = null,
) {
    val isError = errorText != null
    val supportingText =
        when {
            isError -> errorText
            helperText != null -> helperText
            else -> null
        }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = Spacing.Half),
        label = { FieldLabel(label) },
        placeholder = placeholder?.let { { FieldPlaceholder(it) } },
        enabled = enabled,
        singleLine = singleLine,
        isError = isError,
        supportingText = supportingText?.let { { FieldSupporting(it, isError) } },
        textStyle = TypeRamp.Body,
        visualTransformation = if (masked) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (masked) KeyboardType.Password else KeyboardType.Text),
        leadingIcon = null,
        trailingIcon = null,
    )
    androidx.compose.foundation.layout
        .Spacer(modifier = Modifier.padding(top = Spacing.Hair))
}

@Composable
private fun FieldLabel(text: String) {
    Text(text = text.uppercase(), style = TypeRamp.Label, color = Palette.OnCanvasMid)
}

@Composable
private fun FieldPlaceholder(text: String) {
    Text(text = text, style = TypeRamp.Body, color = Palette.OnCanvasFaint)
}

@Composable
private fun FieldSupporting(
    text: String,
    isError: Boolean,
) {
    Text(
        text = text,
        style = TypeRamp.BodySmall,
        color = if (isError) Palette.StatusAlert else Palette.OnCanvasMid,
    )
}

@Preview(showBackground = true)
@Composable
private fun LabeledTextFieldPreview() {
    MarginTheme {
        LabeledTextField(
            value = "ABCD1234",
            onValueChange = {},
            label = "API Key",
            masked = true,
            placeholder = "Paste your key",
            helperText = "Stored encrypted on this device.",
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun LabeledTextFieldErrorPreview() {
    MarginTheme {
        LabeledTextField(
            value = "",
            onValueChange = {},
            label = "API Key",
            errorText = "Key rejected by Garmin.",
        )
    }
}
