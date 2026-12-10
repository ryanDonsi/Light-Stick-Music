package com.lightstick.music.ui.components.device

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.lightstick.device.RF_BROADCAST_WINDOW_MS
import com.lightstick.device.RfBroadcastStatus
import com.lightstick.device.RfConfig
import com.lightstick.device.RfConfigError
import com.lightstick.device.RfConfigException
import com.lightstick.music.core.util.OtaFileCheck

/** FF05 실패를 사용자 문구로 */
fun rfErrorText(t: Throwable): String = rfErrorText((t as? RfConfigException)?.error, t.message)

fun rfErrorText(error: RfConfigError?, detail: String?): String = when (error) {
    RfConfigError.PAIRING_REQUIRED, RfConfigError.PAIRING_FAILED ->
        "채널 설정은 페어링이 필요해요. 페어링 요청이 뜨면 허용한 뒤 다시 시도해 주세요."
    RfConfigError.BOND_MISMATCH -> com.lightstick.music.ui.viewmodel.DeviceViewModel.BOND_MISMATCH_TEXT
    RfConfigError.FIRMWARE_TOO_OLD -> FW_OLD_TEXT
    RfConfigError.NOT_CONNECTED -> "연결이 끊겨 발송이 멈췄어요."
    RfConfigError.NOT_SUPPORTED -> "이 기기는 채널 설정을 지원하지 않아요(펌웨어 2.3 이상 필요)."
    RfConfigError.VERIFY_MISMATCH -> "기기에 쓴 값이 확인되지 않았어요. 다시 시도해 주세요."
    else -> "채널 설정에 실패했어요: ${detail ?: "-"}"
}

private const val FW_OLD_TEXT = "응원봉 펌웨어 2.3.0 이상에서만 채널을 바꿀 수 있어요."

private const val RELAY_NOTE = "리피터를 쓰고 있다면 리피터도 같은 채널로 바꿔 주세요."

/** 11~26 이면 그 값, 아니면 null */
private fun parseChannel(text: String): Int? = text.trim().toIntOrNull()?.takeIf { RfConfig.isValidChannel(it) }

private fun validate(text: String, current: RfConfig?): Pair<Int?, String?> {
    val ch = parseChannel(text) ?: return null to "채널은 11~26 사이로 입력해 주세요."
    if (ch == current?.channel) return null to "이미 채널 ${ch}이에요."
    return ch to null
}

/** 현재 채널 + 채널 입력 칸 (권장 15/20/25/26 칩) */
@Composable
private fun RfChannelInput(current: RfConfig?, readError: String?, text: String, error: String?, onText: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            when {
                current != null -> "현재 채널: ${current.channel}"
                readError != null -> readError
                else -> "현재 채널을 읽는 중…"
            },
            style = MaterialTheme.typography.bodyMedium
        )
        OutlinedTextField(
            value = text,
            onValueChange = { v -> onText(v.filter { it.isDigit() }.take(2)) },
            label = { Text("새 채널 (11~26)") },
            singleLine = true,
            isError = text.isNotEmpty() && parseChannel(text) == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RfConfig.RECOMMENDED_CHANNELS.forEach { ch ->
                FilterChip(selected = text == ch.toString(), onClick = { onText(ch.toString()) }, label = { Text("$ch") })
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
}

/**
 * 기기 상세 → RF 채널 (FF05 직접 변경, 규격 v2.3 §2.9). 중계기는 바꾸기 전에 "먼저 응원봉을 옮기라"는 확인을 받고,
 * 그 화면에서 채널 변경 발송으로 바로 갈 수 있다.
 */
@Composable
fun RfChannelDialog(
    target: OtaFileCheck.Target?,
    /** false = 2.3.0 미만 응원봉(FF05 읽기 전용): 현재 값만 보여 준다 */
    canWrite: Boolean,
    read: ((Result<RfConfig>) -> Unit) -> Unit,
    write: (channel: Int, (Result<RfConfig>) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onGoBroadcast: () -> Unit
) {
    var current by remember { mutableStateOf<RfConfig?>(null) }
    var readError by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }
    var confirmChannel by remember { mutableStateOf<Int?>(null) }
    var writing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        read { r ->
            r.onSuccess { current = it; if (text.isEmpty()) text = it.channel.toString() }
                .onFailure { readError = rfErrorText(it) }
        }
    }

    val resultText = result
    val ch = confirmChannel
    when {
        resultText != null -> AlertDialog(
            onDismissRequest = onDismiss,
            text = { Text(resultText) },
            confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } }
        )
        ch != null -> AlertDialog(
            onDismissRequest = { if (!writing) confirmChannel = null },
            properties = DialogProperties(dismissOnClickOutside = !writing, dismissOnBackPress = !writing),
            text = {
                Text(
                    if (writing) "채널을 바꾸는 중…"
                    else when (target) {
                        OtaFileCheck.Target.RL ->
                            "중계기와 응원봉의 채널이 다르면 응원봉이 동작하지 않습니다.\n" +
                                "먼저 \"응원봉 채널 변경 발송\"으로 응원봉 채널을 바꾼 뒤 중계기 채널을 바꿔 주세요.\n\n" +
                                "중계기를 채널 ${ch}로 바꿀까요?"
                        OtaFileCheck.Target.RP ->
                            "리피터는 중계기와 같은 채널이어야 신호를 전달합니다.\n\n리피터를 채널 ${ch}로 바꿀까요?"
                        else -> "응원봉은 다음에 RF 모드로 켤 때부터 새 채널이 적용됩니다.\n\n채널 ${ch}로 바꿀까요?"
                    }
                )
            },
            confirmButton = {
                TextButton(enabled = !writing, onClick = {
                    writing = true
                    write(ch) { r ->
                        writing = false
                        result = r.fold(
                            onSuccess = { cfg ->
                                "채널 ${cfg.channel}로 바꿨어요." + when (target) {
                                    OtaFileCheck.Target.RL -> "\n\n$RELAY_NOTE"
                                    OtaFileCheck.Target.WAND, null -> "\n\n다음 RF 모드 부팅부터 적용됩니다."
                                    else -> ""
                                }
                            },
                            onFailure = { rfErrorText(it) }
                        )
                    }
                }) { Text("계속") }
            },
            dismissButton = {
                Row {
                    if (target == OtaFileCheck.Target.RL) {
                        TextButton(enabled = !writing, onClick = onGoBroadcast) { Text("채널 변경 발송으로 이동") }
                    }
                    TextButton(enabled = !writing, onClick = { confirmChannel = null }) { Text("취소") }
                }
            }
        )
        else -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("RF 채널") },
            text = {
                if (canWrite) RfChannelInput(current, readError, text, inputError) { text = it; inputError = null }
                else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(current?.let { "현재 채널: ${it.channel}" } ?: readError ?: "현재 채널을 읽는 중…")
                    Text(FW_OLD_TEXT, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                if (canWrite) TextButton(onClick = {
                    val (c, err) = validate(text, current)
                    inputError = err
                    if (c != null) confirmChannel = c
                }) { Text("적용") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } }
        )
    }
}

/**
 * 중계기 상세 → 응원봉 채널 변경 발송 (FF0A cmdIndex 6/7, 규격 v2.3 §2.7).
 * 발송 중에는 닫을 수 없고 SDK 가 다른 전송을 모두 막는다. "완료"(또는 시간 만료) 하면 SDK 가 중계기 FF05 도
 * 같은 채널로 바꾸고 확인한다. 끝나면 도달 확인 신호(흰색 1초 깜빡임)를 보낼지 묻는다. CANCEL 은 "중단" 때만.
 */
@Composable
fun RfBroadcastDialog(
    status: RfBroadcastStatus?,
    read: ((Result<RfConfig>) -> Unit) -> Unit,
    start: (channel: Int) -> Boolean,
    finish: () -> Unit,
    cancel: () -> Unit,
    writeRelay: (channel: Int, (Result<RfConfig>) -> Unit) -> Unit,
    sendConfirm: () -> Boolean,
    onClose: () -> Unit
) {
    var current by remember { mutableStateOf<RfConfig?>(null) }
    var readError by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }
    // 발송 중에 화면을 다시 열면 진행 중인 발송을 그대로 보여 준다
    var channel by remember { mutableStateOf(status?.takeIf { !it.state.isEnded }?.target?.channel) }
    var inputError by remember { mutableStateOf<String?>(null) }
    var relayWriting by remember { mutableStateOf(false) }
    var relayError by remember { mutableStateOf<String?>(null) }
    var relayRetryOk by remember { mutableStateOf(false) }
    var confirmSent by remember { mutableStateOf(false) }
    var confirmFailed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        read { r -> r.onSuccess { current = it }.onFailure { readError = rfErrorText(it) } }
    }
    val st = if (channel == null) null else status
    val running = st?.state == RfBroadcastStatus.State.RUNNING
    val applying = st?.state == RfBroadcastStatus.State.APPLYING_RELAY
    val busy = running || applying || relayWriting
    val relayDone = st?.state?.relayApplied == true || relayRetryOk
    // 중계기 변경만 실패(연결은 살아 있음): 다시 시도할 수 있다
    val relayFailed = st?.state == RfBroadcastStatus.State.FAILED && st.error != RfConfigError.NOT_CONNECTED
    val ch = channel

    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        properties = DialogProperties(dismissOnClickOutside = false, dismissOnBackPress = !busy),
        title = { Text("응원봉 채널 변경 발송") },
        text = {
            when {
                confirmSent -> Text("확인 신호를 보냈어요. 새 채널의 응원봉이 흰색으로 1초 깜빡이면 정상이에요.")
                confirmFailed -> Text("확인 신호를 보내지 못했어요.")
                relayError != null -> Text("응원봉 발송은 끝났지만 중계기를 채널 ${ch}로 바꾸지 못했어요.\n$relayError\n\n다시 시도할까요?")
                relayWriting || applying -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("발송을 마쳤어요. 중계기를 채널 ${ch}로 바꾸는 중…\n페어링 요청이 뜨면 허용해 주세요.")
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                st == null || ch == null -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "중계기가 현재 채널로 \"채널 ${parseChannel(text) ?: RfConfig.DEFAULT_CHANNEL}로 옮기라\"는 신호를 보냅니다. " +
                            "신호를 받은 응원봉이 흰색으로 빠르게 깜빡이면 버튼을 눌러 확정해 주세요.\n" +
                            "\"완료\"를 누르면 중계기도 같은 채널로 바뀝니다. " +
                            "발송하는 동안에는 다른 전송이 모두 멈추고, 앱을 화면에 켜 두어야 합니다.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    RfChannelInput(current, readError, text, inputError) { text = it; inputError = null }
                }
                running -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("채널 $ch 발송 중 · 남은 시간 ${(st!!.remainingMs + 999) / 1000}초\n응원봉 버튼을 눌러 확정해 주세요.")
                    LinearProgressIndicator(
                        progress = { (st!!.remainingMs.toFloat() / RF_BROADCAST_WINDOW_MS).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                st!!.state == RfBroadcastStatus.State.CANCELLED -> Text("발송을 중단했어요. 응원봉은 원래 채널 그대로예요.")
                relayDone -> Text(
                    "버튼을 누른 응원봉과 중계기가 채널 ${ch}로 옮겨졌어요.\n$RELAY_NOTE\n\n" +
                        "도달 확인 신호(흰색 1초 깜빡임)를 보낼까요?"
                )
                relayFailed -> Text("응원봉 발송은 끝났지만 중계기를 채널 ${ch}로 바꾸지 못했어요.\n${rfErrorText(st!!.error, null)}\n\n다시 시도할까요?")
                else -> Text("연결이 끊겨 발송이 멈췄어요.")
            }
        },
        confirmButton = {
            when {
                confirmSent || confirmFailed -> TextButton(onClick = onClose) { Text("닫기") }
                relayWriting || applying -> {}
                st == null || ch == null -> TextButton(onClick = {
                    val (c, err) = validate(text, current)
                    inputError = err
                    if (c != null) {
                        if (start(c)) channel = c else inputError = "발송을 시작하지 못했어요."
                    }
                }) { Text("발송 시작") }
                running -> TextButton(onClick = finish) { Text("완료") }
                relayDone -> TextButton(onClick = {
                    confirmSent = sendConfirm()
                    confirmFailed = !confirmSent
                }) { Text("확인 신호 보내기") }
                relayFailed || relayError != null -> TextButton(onClick = {
                    relayWriting = true
                    relayError = null
                    writeRelay(ch!!) { r ->
                        relayWriting = false
                        r.onSuccess { relayRetryOk = true }.onFailure { relayError = rfErrorText(it) }
                    }
                }) { Text("다시 시도") }
                else -> TextButton(onClick = onClose) { Text("닫기") }
            }
        },
        dismissButton = {
            when {
                confirmSent || confirmFailed || relayWriting || applying -> {}
                st == null || ch == null -> TextButton(onClick = onClose) { Text("취소") }
                running -> TextButton(onClick = cancel) { Text("중단", color = MaterialTheme.colorScheme.error) }
                relayDone || relayFailed || relayError != null -> TextButton(onClick = onClose) { Text("닫기") }
                else -> {}
            }
        }
    )
}
