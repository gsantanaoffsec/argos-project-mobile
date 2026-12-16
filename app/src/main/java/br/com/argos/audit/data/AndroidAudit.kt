package br.com.argos.audit.data

import android.Manifest.permission
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.os.Build
import android.view.accessibility.AccessibilityManager
import br.com.argos.audit.domain.*

class AndroidAudit(context: Context) {
    private val context = context.applicationContext
    private val pm = this.context.packageManager

    @Suppress("DEPRECATION")
    fun scan(checkActive: () -> Unit): List<AuditedApp> {
        checkActive()
        val accessible = runCatching {
            context.getSystemService(AccessibilityManager::class.java)
                ?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                ?.mapNotNull { it.resolveInfo?.serviceInfo?.packageName }?.toSet()
        }.getOrNull()
        val admins = runCatching {
            context.getSystemService(DevicePolicyManager::class.java)?.let { manager ->
                manager.activeAdmins.orEmpty().map { it.packageName }.toSet()
            }
        }.getOrNull()
        val operations = context.getSystemService(AppOpsManager::class.java)
        val dangerous = mutableMapOf<String, Boolean>()
        return pm.getInstalledPackages(PackageManager.GET_PERMISSIONS).mapNotNull { pkg ->
            checkActive()
            val info = pkg.applicationInfo ?: return@mapNotNull null
            if (pkg.packageName == context.packageName) return@mapNotNull null
            val name = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(pkg.packageName)
                .replace(Regex("[\\p{Cc}\\u202A-\\u202E\\u2066-\\u2069]"), " ").trim().take(160)
                .ifBlank { pkg.packageName }
            val permissions = pkg.requestedPermissions.orEmpty().mapIndexed { index, id ->
                val granted = pkg.requestedPermissionsFlags?.getOrNull(index)?.let {
                    it and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
                }
                val runtime = dangerous.getOrPut(id) {
                    runCatching {
                        pm.getPermissionInfo(id, 0).protectionLevel and PermissionInfo.PROTECTION_MASK_BASE ==
                            PermissionInfo.PROTECTION_DANGEROUS
                    }.getOrDefault(false)
                }
                PermissionEntry(id, granted, runtime)
            }.sortedBy { it.name }
            val declared = permissions.mapTo(hashSetOf()) { it.name }
            val (source, installer) = installation(info)
            AuditedApp(
                name, pkg.packageName, installer, pkg.firstInstallTime, pkg.lastUpdateTime, permissions,
                Evidence(
                    source = source,
                    accessibility = membership(accessible, pkg.packageName),
                    admin = membership(admins, pkg.packageName),
                    overlay = special(operations, info, permission.SYSTEM_ALERT_WINDOW in declared,
                        AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW),
                    installApps = special(operations, info, permission.REQUEST_INSTALL_PACKAGES in declared,
                        AppOpsManager.permissionToOp(permission.REQUEST_INSTALL_PACKAGES)),
                    bootRequested = permission.RECEIVE_BOOT_COMPLETED in declared,
                    cameraOrMicGranted = permissions.any {
                        it.granted == true && (it.name == permission.CAMERA || it.name == permission.RECORD_AUDIO)
                    },
                    name = nameFlag(name),
                ),
                isSystem = info.flags and ApplicationInfo.FLAG_SYSTEM != 0,
            )
        }.sortedWith(compareByDescending<AuditedApp> { it.risk.level }.thenByDescending { it.risk.score }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }.thenBy { it.id })
    }

    @Suppress("DEPRECATION")
    private fun installation(app: ApplicationInfo): Pair<Source, String?> {
        val system = app.flags and ApplicationInfo.FLAG_SYSTEM != 0
        val packageId = app.packageName
        return runCatching {
            val details = if (Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(packageId) else null
            val installer = if (Build.VERSION.SDK_INT >= 30) {
                details?.installingPackageName ?: details?.initiatingPackageName
            } else pm.getInstallerPackageName(packageId)
            val kind = if (Build.VERSION.SDK_INT >= 33) details?.packageSource else null
            val source = when {
                kind == PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE ||
                    kind == PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE -> Source.LOCAL_FILE
                installer != null && installer in stores && isSystemPackage(installer) -> Source.STORE
                kind == PackageInstaller.PACKAGE_SOURCE_STORE -> Source.REPORTED_STORE
                system && installer == null -> Source.SYSTEM
                installer != null || kind == PackageInstaller.PACKAGE_SOURCE_OTHER -> Source.OTHER
                else -> Source.UNKNOWN
            }
            source to installer
        }.getOrDefault(Source.UNKNOWN to null)
    }

    @Suppress("DEPRECATION")
    private fun isSystemPackage(id: String): Boolean = runCatching {
        pm.getApplicationInfo(id, 0).flags and ApplicationInfo.FLAG_SYSTEM != 0
    }.getOrDefault(false)

    @Suppress("DEPRECATION")
    private fun special(ops: AppOpsManager?, app: ApplicationInfo, declared: Boolean, op: String?): State {
        if (!declared) return State.UNKNOWN
        if (op == null) return State.DECLARED
        val mode = runCatching {
            if (Build.VERSION.SDK_INT >= 29) ops?.unsafeCheckOpNoThrow(op, app.uid, app.packageName)
            else ops?.checkOpNoThrow(op, app.uid, app.packageName)
        }.getOrNull()
        return when (mode) {
            AppOpsManager.MODE_ALLOWED -> State.ON
            AppOpsManager.MODE_IGNORED -> State.OFF
            else -> State.DECLARED
        }
    }

    private fun membership(packages: Set<String>?, packageId: String): State = when {
        packages == null -> State.UNKNOWN
        packageId in packages -> State.ON
        else -> State.OFF
    }

    private companion object {
        val stores = setOf("com.android.vending", "com.sec.android.app.samsungapps", "com.amazon.venezia",
            "com.huawei.appmarket", "com.xiaomi.mipicks", "com.xiaomi.market")
    }
}
