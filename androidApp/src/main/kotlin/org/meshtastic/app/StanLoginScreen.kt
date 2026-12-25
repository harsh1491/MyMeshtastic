package org.meshtastic.app

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import org.meshtastic.core.ui.util.AccessControlState
import org.meshtastic.core.ui.util.AccessRole

object StanAuthConfig {
    // Kept for backwards compatibility; update per-role entries below when changing passwords.
    const val VALID_LOGIN_ID = "admin"
    const val VALID_PASSWORD = "admin"

    private data class RoleCredentials(val loginId: String, val password: String)

    private val credentialsByRole = mapOf(
        AccessRole.ADMIN to RoleCredentials(VALID_LOGIN_ID, VALID_PASSWORD),
        AccessRole.SOLDIER to RoleCredentials(VALID_LOGIN_ID, VALID_PASSWORD),
        AccessRole.VIEW to RoleCredentials(VALID_LOGIN_ID, VALID_PASSWORD),
    )

    fun validate(role: AccessRole, loginId: String, password: String): Boolean {
        val expected = credentialsByRole[role] ?: return false
        return loginId.trim() == expected.loginId && password == expected.password
    }
}

object StanAuthManager {
    private const val TAG = "StanAuth"
    private const val PREFS_NAME = "stan_auth"
    private const val KEY_IS_LOGGED_IN = "is_logged_in"
    private const val KEY_ACCESS_ROLE = "access_role"

    private val mainHandler = Handler(Looper.getMainLooper())

    var isAuthenticated by mutableStateOf(false)
        private set

    var currentRole by mutableStateOf(AccessRole.VIEW)
        private set

    // Kept as a property so Android's WeakHashMap listener is never garbage-collected
    private var prefListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        applyStateFromPrefs(prefs)

        if (prefListener == null) {
            prefListener = SharedPreferences.OnSharedPreferenceChangeListener { sharedPrefs, key ->
                if (key == KEY_IS_LOGGED_IN || key == KEY_ACCESS_ROLE) {
                    mainHandler.post { applyStateFromPrefs(sharedPrefs) }
                }
            }
            prefs.registerOnSharedPreferenceChangeListener(prefListener)
        }
    }

    private fun applyStateFromPrefs(prefs: SharedPreferences) {
        val loggedIn = prefs.getBoolean(KEY_IS_LOGGED_IN, false)
        val rawRole = prefs.getString(KEY_ACCESS_ROLE, null)
        val parsedRole = AccessRole.fromStoredName(rawRole)

        if (loggedIn && parsedRole != null) {
            currentRole = parsedRole
            isAuthenticated = true
            AccessControlState.setRole(parsedRole)
            Log.d(TAG, "State synced -> authenticated=true, role=${parsedRole.name}")
        } else {
            if (loggedIn) {
                prefs.edit()
                    .putBoolean(KEY_IS_LOGGED_IN, false)
                    .remove(KEY_ACCESS_ROLE)
                    .apply()
            }
            currentRole = AccessRole.VIEW
            isAuthenticated = false
            AccessControlState.resetToViewOnly()
            Log.d(TAG, "State synced -> authenticated=false (rawRole=$rawRole)")
        }
    }

    fun login(context: Context, role: AccessRole) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_IS_LOGGED_IN, true)
            .putString(KEY_ACCESS_ROLE, role.name)
            .apply()
        currentRole = role
        isAuthenticated = true
        AccessControlState.setRole(role)
        Log.d(TAG, "Logged in as ${role.name}")
    }

    fun logout(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_IS_LOGGED_IN, false)
            .remove(KEY_ACCESS_ROLE)
            .apply()
        currentRole = AccessRole.VIEW
        isAuthenticated = false
        AccessControlState.resetToViewOnly()
        Log.d(TAG, "Logged out -> reset to VIEW")
    }
}

@Composable
fun StanLoginScreen(
    onLoginSuccess: (AccessRole) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    var selectedRole by remember { mutableStateOf(AccessRole.ADMIN) }
    var roleMenuExpanded by remember { mutableStateOf(false) }
    var loginId by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    // Pressing Back on the login screen closes the app cleanly
    BackHandler {
        (context as? Activity)?.finish()
    }

    fun attemptLogin() {
        if (isSubmitting) return
        focusManager.clearFocus()
        val trimmedId = loginId.trim()
        if (trimmedId.isEmpty() || password.isEmpty()) {
            errorMessage = "Enter Login ID and Password"
            return
        }
        if (StanAuthConfig.validate(selectedRole, trimmedId, password)) {
            isSubmitting = true
            errorMessage = null
            StanAuthManager.login(context, selectedRole)
            onLoginSuccess(selectedRole)
        } else {
            errorMessage = "Invalid Login ID or Password"
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Card(
                modifier = Modifier
                    .widthIn(max = 380.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "STAN ACCESS CONTROL",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Select access level and enter credentials",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    // ── Access Level Dropdown (Admin / Soldier / View) ──
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = selectedRole.displayName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Access Level") },
                            singleLine = true,
                            trailingIcon = {
                                Text(
                                    text = if (roleMenuExpanded) "▲" else "▼",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clickable {
                                    focusManager.clearFocus()
                                    roleMenuExpanded = true
                                },
                        )
                        DropdownMenu(
                            expanded = roleMenuExpanded,
                            onDismissRequest = { roleMenuExpanded = false },
                        ) {
                            AccessRole.entries.forEach { role ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = role.displayName,
                                            fontWeight = if (role == selectedRole) {
                                                FontWeight.Bold
                                            } else {
                                                FontWeight.Normal
                                            },
                                            color = if (role == selectedRole) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                        )
                                    },
                                    onClick = {
                                        selectedRole = role
                                        roleMenuExpanded = false
                                        if (errorMessage != null) errorMessage = null
                                    },
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = loginId,
                        onValueChange = {
                            loginId = it
                            if (errorMessage != null) errorMessage = null
                        },
                        label = { Text("Login ID") },
                        singleLine = true,
                        isError = errorMessage != null,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) },
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            if (errorMessage != null) errorMessage = null
                        },
                        label = { Text("Password") },
                        singleLine = true,
                        isError = errorMessage != null,
                        visualTransformation = if (passwordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            Text(
                                text = if (passwordVisible) "Hide" else "Show",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clickable { passwordVisible = !passwordVisible }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { attemptLogin() },
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (errorMessage != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = errorMessage.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    Button(
                        onClick = { attemptLogin() },
                        enabled = !isSubmitting,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Text(
                            text = "LOGIN",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}