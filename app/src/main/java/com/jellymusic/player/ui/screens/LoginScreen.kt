package com.jellymusic.player.ui.screens

import com.jellymusic.player.ui.theme.Ti

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jellymusic.player.ui.LoginUiState
import com.jellymusic.player.ui.theme.AccentGreen
import com.jellymusic.player.ui.theme.OnAccent

@Composable
fun LoginScreen(
    loginState: LoginUiState,
    onLogin: (server: String, user: String, pass: String) -> Unit,
) {
    var server by remember { mutableStateOf("https://") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    val isLoading = loginState is LoginUiState.Loading
    val errorMessage = (loginState as? LoginUiState.Error)?.message

    Column(
        modifier = Modifier
            .fillMaxSize()
            // The app draws edge to edge: keep clear of the status bar and of
            // the navigation buttons (the other screens get this from the
            // Root, the login does not), then move up with the keyboard.
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(32.dp))

        // Logo: rounded square with an accent gradient and a music note.
        val logoShape = RoundedCornerShape(26.dp)
        Box(
            modifier = Modifier
                .size(76.dp)
                .shadow(12.dp, logoShape, ambientColor = AccentGreen, spotColor = AccentGreen)
                .clip(logoShape)
                .background(Brush.linearGradient(listOf(lerp(AccentGreen, Color.White, 0.22f), AccentGreen))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Ti.Music, contentDescription = null, tint = OnAccent, modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text(
            "JellyMusic",
            fontSize = 30.sp,
            lineHeight = 36.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Liga-te ao teu servidor Jellyfin",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(28.dp))

        val cardShape = RoundedCornerShape(24.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(3.dp, cardShape)
                .clip(cardShape)
                .background(MaterialTheme.colorScheme.surface)
                .padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LoginField(
                label = "Endereço do servidor",
                value = server,
                onValueChange = { server = it },
                placeholder = "https://jellyfin.exemplo.com",
                icon = Ti.World,
                keyboardType = KeyboardType.Uri,
                helper = "Só são aceites ligações HTTPS",
            )
            LoginField(
                label = "Utilizador",
                value = username,
                onValueChange = { username = it },
                placeholder = "O teu utilizador",
                icon = Ti.User,
                isError = errorMessage != null,
            )
            LoginField(
                label = "Palavra-passe",
                value = password,
                onValueChange = { password = it },
                placeholder = "A tua palavra-passe",
                icon = Ti.Lock,
                keyboardType = KeyboardType.Password,
                isError = errorMessage != null,
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailing = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            if (passwordVisible) Ti.EyeOff else Ti.Eye,
                            contentDescription = if (passwordVisible) "Esconder palavra-passe" else "Mostrar palavra-passe",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )

            if (errorMessage != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        Ti.AlertCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }

            Button(
                onClick = { onLogin(server, username, password) },
                enabled = !isLoading && server.isNotBlank() && username.isNotBlank() && password.isNotBlank(),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentGreen,
                    contentColor = OnAccent,
                    disabledContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                    disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.40f),
                ),
                modifier = Modifier.padding(top = 4.dp).fillMaxWidth().height(54.dp),
            ) {
                if (isLoading) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(22.dp), color = OnAccent)
                } else {
                    Text("Entrar", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Text(
            "A ligação usa sempre TLS/HTTPS e as credenciais são trocadas apenas com o teu servidor.",
            fontSize = 12.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp).padding(bottom = 24.dp),
        )
    }
}

/**
 * A field with its label above, a soft filled background and no outline; the
 * focused field gets a ring in the accent colour, a field in error a red one.
 */
@Composable
private fun LoginField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    keyboardType: KeyboardType = KeyboardType.Text,
    helper: String? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val surface = MaterialTheme.colorScheme.surface
    val resting = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f).compositeOver(surface)
    val ring = when {
        isError -> MaterialTheme.colorScheme.error
        focused -> AccentGreen
        else -> Color.Transparent
    }
    val shape = RoundedCornerShape(16.dp)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        TextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder) },
            leadingIcon = {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (focused && !isError) AccentGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            },
            trailingIcon = trailing,
            singleLine = true,
            isError = isError,
            interactionSource = interaction,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            visualTransformation = visualTransformation,
            shape = shape,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = surface,
                unfocusedContainerColor = resting,
                errorContainerColor = surface,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                errorIndicatorColor = Color.Transparent,
                cursorColor = AccentGreen,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .border(2.dp, ring, shape),
        )
        if (helper != null) {
            Row(
                modifier = Modifier.padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    Ti.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    helper,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
