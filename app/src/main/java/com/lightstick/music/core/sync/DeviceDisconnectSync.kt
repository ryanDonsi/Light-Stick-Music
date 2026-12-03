package com.lightstick.music.core.sync

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.lightstick.device.ConnectionState
import com.lightstick.device.Device
import com.lightstick.LSBluetooth
import com.lightstick.music.BuildConfig

/**
 * 연결 해제 연동 (Light-Stick-EfxCreator 와 규칙 동일)
 *
 * 안드로이드는 한 앱이 연결을 끊어도 다른 앱이 같은 응원봉 연결을 쥐고 있으면 물리 연결을 유지한다.
 * - 사용자가 직접 해제했을 때만 상대 앱에 명시적 브로드캐스트로 알린다.
 * - 받은 앱은 해당 MAC 의 자기 연결만 SDK 로 직접 끊는다 (다시 알리지 않음 → 반복 방지).
 *
 * 받는 쪽은 매니페스트에 선언한 [PeerDisconnectReceiver] 다. 예전처럼 코드에서 동적 등록하면
 * Android 14+ 는 백그라운드(캐시) 상태 앱에 브로드캐스트를 앱이 다시 화면에 나올 때까지 미뤄서,
 * 그동안 상대 앱이 연결을 계속 쥐고 있어 "해제가 안 된다"로 보였다 (2026-12-03 로그에서 확인:
 * 미뤄진 알림 두 개가 앱 복귀 때 같은 ms 에 한꺼번에 도착).
 *
 * TODO(보류): 서명 기반 보호는 현재 적용하지 않음 (exported, 권한 없음).
 *  - 하는 일이 "연결 해제"뿐이라 위험이 낮아 보류 결정.
 *  - 추후 적용 시: 두 앱의 앱 서명 키가 같은지 먼저 확인 → 같으면 signature 수준 커스텀 권한으로 보호.
 */
object DeviceDisconnectSync {
    internal const val TAG = "DisconnectSync"
    const val ACTION = "com.lightstick.action.DISCONNECT_DEVICE"
    const val EXTRA_MAC = "mac"
    /** 보낸 시각(System.currentTimeMillis). 너무 늦게 도착한 알림으로 새 연결을 끊지 않도록 받는 쪽이 거른다 */
    const val EXTRA_SENT_AT = "sentAt"
    internal const val STALE_AFTER_MS = 10_000L
    private const val PEER_PACKAGE = "com.efxcreator"

    // 앱 Log 래퍼는 TAG 화이트리스트로 걸러지므로, 연동 진단용으로 직접 출력 (debug 빌드 한정)
    internal fun dlog(msg: String) {
        if (BuildConfig.DEBUG) Log.d(TAG, msg)
    }

    fun notifyPeer(context: Context, mac: String) {
        dlog("send DISCONNECT -> $PEER_PACKAGE mac=$mac")
        try {
            context.sendBroadcast(
                Intent(ACTION).setPackage(PEER_PACKAGE)
                    .putExtra(EXTRA_MAC, mac)
                    .putExtra(EXTRA_SENT_AT, System.currentTimeMillis())
            )
        } catch (e: Exception) {
            Log.w(TAG, "notify failed: ${e.message}")
        }
    }
}

/**
 * 상대 앱(EfxCreator)이 보낸 "사용자가 직접 해제함" 알림을 받는다. AndroidManifest 에 선언되어 있어
 * 앱이 백그라운드에 있어도 바로 받는다. 프로세스가 없으면 시작되는데, 이때 Application 이 SDK 를 초기화하며
 * 시스템 연결 복원을 시작할 수 있으므로, 연결 목록에 없어도 그 MAC 의 진행 중인 연결까지 취소한다.
 */
class PeerDisconnectReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != DeviceDisconnectSync.ACTION) return
        val mac = intent.getStringExtra(DeviceDisconnectSync.EXTRA_MAC) ?: return
        val sentAt = intent.getLongExtra(DeviceDisconnectSync.EXTRA_SENT_AT, 0L)
        val ageMs = if (sentAt > 0L) System.currentTimeMillis() - sentAt else -1L
        if (ageMs > DeviceDisconnectSync.STALE_AFTER_MS) {
            DeviceDisconnectSync.dlog("recv DISCONNECT mac=$mac ignored: stale (${ageMs}ms)")
            return
        }
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT)
            != PackageManager.PERMISSION_GRANTED) {
            DeviceDisconnectSync.dlog("recv DISCONNECT mac=$mac ignored: BLUETOOTH_CONNECT not granted")
            return
        }
        runCatching {
            val connected = runCatching { LSBluetooth.connectedDevices() }.getOrDefault(emptyList())
            DeviceDisconnectSync.dlog("recv DISCONNECT mac=$mac ageMs=$ageMs, connected=${connected.map { it.mac }}")
            val device = connected.firstOrNull { it.mac.equals(mac, ignoreCase = true) }
            if (device != null) {
                device.stopTimeline()
                device.disconnect()
            } else {
                // 연결 중(앱 시작 시 시스템 연결 복원 포함)이면 그 연결도 취소한다
                val key = LSBluetooth.observeConnectionStates().value.keys
                    .firstOrNull { it.equals(mac, ignoreCase = true) }
                if (key != null && LSBluetooth.observeConnectionStates().value[key] is ConnectionState.Connecting) {
                    Device(key).disconnect()
                }
            }
        }.onFailure { Log.w(DeviceDisconnectSync.TAG, "disconnect failed: ${it.message}") }
    }
}
