package org.meshtastic.core.ui.util

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AccessRole(
    val displayName: String,
    val shortDescription: String,
) {
    ADMIN(
        displayName = "Admin",
        shortDescription = "Full access including remote wipe & all settings",
    ),
    SOLDIER(
        displayName = "Soldier",
        shortDescription = "Field operations with restricted settings",
    ),
    VIEW(
        displayName = "View",
        shortDescription = "Read-only monitoring (radio link & logout active)",
    );

    companion object {
        fun fromStoredName(raw: String?): AccessRole? =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
    }
}

data class AccessPermissions(
    val role: AccessRole,
    val canSeeAllSettings: Boolean,
    val canEditSettings: Boolean,
    val canEditBattlefieldConfig: Boolean,
    val canTriggerLocalWipe: Boolean,
    val canRecordMission: Boolean,
    val canManageZones: Boolean,
    val canSendQuickDmAndInterrogate: Boolean,
    val canRemoteWipe: Boolean,
    val canSendMessages: Boolean,
    val canModifyNodes: Boolean,
    val canInteractWithNodes: Boolean,
    val canManageRadioLink: Boolean,
    val canLogout: Boolean,
) {
    val isViewOnly: Boolean
        get() = role == AccessRole.VIEW

    companion object {
        val ViewOnly: AccessPermissions = forRole(AccessRole.VIEW)

        fun forRole(role: AccessRole): AccessPermissions = when (role) {
            AccessRole.ADMIN -> AccessPermissions(
                role = AccessRole.ADMIN,
                canSeeAllSettings = true,
                canEditSettings = true,
                canEditBattlefieldConfig = true,
                canTriggerLocalWipe = true,
                canRecordMission = true,
                canManageZones = true,
                canSendQuickDmAndInterrogate = true,
                canRemoteWipe = true,
                canSendMessages = true,
                canModifyNodes = true,
                canInteractWithNodes = true,
                canManageRadioLink = true,
                canLogout = true,
            )

            AccessRole.SOLDIER -> AccessPermissions(
                role = AccessRole.SOLDIER,
                canSeeAllSettings = false,
                canEditSettings = true,
                canEditBattlefieldConfig = true,
                canTriggerLocalWipe = true,
                canRecordMission = true,
                canManageZones = true,
                canSendQuickDmAndInterrogate = true,
                canRemoteWipe = false,
                canSendMessages = true,
                canModifyNodes = true,
                canInteractWithNodes = true,
                canManageRadioLink = true,
                canLogout = true,
            )

            AccessRole.VIEW -> AccessPermissions(
                role = AccessRole.VIEW,
                canSeeAllSettings = false,
                canEditSettings = false,
                canEditBattlefieldConfig = false,
                canTriggerLocalWipe = false,
                canRecordMission = false,
                canManageZones = false,
                canSendQuickDmAndInterrogate = false,
                canRemoteWipe = false,
                canSendMessages = false,
                canModifyNodes = false,
                canInteractWithNodes = false,
                canManageRadioLink = true,
                canLogout = true,
            )
        }
    }
}

/**
 * Process-wide access state for non-Composable guards (ViewModels, controllers, handlers).
 * Defaults to lowest privilege (VIEW) until explicitly authenticated.
 */
object AccessControlState {
    private val _roleFlow = MutableStateFlow(AccessRole.VIEW)
    val roleFlow: StateFlow<AccessRole> = _roleFlow.asStateFlow()

    val currentRole: AccessRole
        get() = _roleFlow.value

    val permissions: AccessPermissions
        get() = AccessPermissions.forRole(_roleFlow.value)

    fun setRole(role: AccessRole) {
        _roleFlow.value = role
    }

    fun resetToViewOnly() {
        _roleFlow.value = AccessRole.VIEW
    }
}

/**
 * Compose-level access state. Fails closed to ViewOnly if accessed outside a provider
 * (e.g., Compose previews or early startup).
 */
val LocalAccessPermissions = staticCompositionLocalOf { AccessPermissions.ViewOnly }