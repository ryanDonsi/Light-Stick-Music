package com.lightstick.music.ui.screen.device

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lightstick.music.BuildConfig
import com.lightstick.music.data.model.DeviceDetailInfo
import com.lightstick.music.ui.components.common.BaseButton
import com.lightstick.music.ui.components.common.ButtonStyle
import com.lightstick.music.ui.components.common.CustomChip
import com.lightstick.music.ui.components.common.CustomTopBar
import com.lightstick.music.ui.components.common.CommonProgressBar
import com.lightstick.music.ui.components.device.DeviceInfoHeader
import com.lightstick.music.ui.components.device.SettingLabel
import com.lightstick.music.ui.components.device.SettingToggleItem
import com.lightstick.music.ui.theme.customColors
import com.lightstick.music.ui.theme.surfaceGlass

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceDetailScreen(
    deviceName: String,
    macAddress: String,
    rssi: Int,
    batteryLevel: Int?,
    deviceInfo: DeviceDetailInfo?,
    callEventEnabled: Boolean,
    smsEventEnabled: Boolean,
    broadcastingEnabled: Boolean,
    broadcastingSupported: Boolean,
    isOtaInProgress: Boolean,
    otaProgress: Int,
    onBackClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    onDeviceInfoClick: () -> Unit,
    onCallEventToggle: (Boolean) -> Unit,
    onSmsEventToggle: (Boolean) -> Unit,
    onBroadcastingToggle: (Boolean) -> Unit,
    onFindClick: () -> Unit,
    isGroupEffectAllowed: Boolean,
    onGroupAssignClick: () -> Unit,
    /** FF0A(Control) 미지원 기기에서는 호출 쪽에서 경고를 띄우고 동작을 막는다 */
    onSystemOffClick: () -> Unit,
    /** 어플리케이션 제어 해제 = SHOW_EXIT(v2.3 잠금 해제) */
    onReleaseAppControlClick: () -> Unit,
    onOtaUpdateClick: () -> Unit,
    onAbortOta: () -> Unit,
    modifier: Modifier = Modifier,
    /** FF05(RF 설정)가 있는 기기 — 중계기·리피터·v2.3 응원봉 (규격 v2.3 §2.9) */
    rfChannelSupported: Boolean = false,
    onRfChannelClick: () -> Unit = {},
    /** 중계기면 "응원봉 채널 변경 발송"(FF0A 6/7, §2.7)을 보여 준다 */
    rfBroadcastSupported: Boolean = false,
    onRfBroadcastClick: () -> Unit = {},
    /** false면 상단 타이틀 바를 그리지 않는다 (태블릿 설정 화면: 전체 폭 타이틀 바를 위에 따로 둠) */
    showTopBar: Boolean = true
) {
    Scaffold(
        topBar = {
            if (showTopBar) {
                CustomTopBar(
                    title = "연결된 기기",
                    showBackButton = true,
                    onBackClick = onBackClick
                )
            }
        },
        containerColor = MaterialTheme.customColors.background
    ) { paddingValues ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(
                    top = paddingValues.calculateTopPadding(),
                    bottom = paddingValues.calculateBottomPadding()
                )
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 24.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.Top
        ) {

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.customColors.surfaceGlass
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 24.dp,
                            top = 12.dp,
                            end = 20.dp,
                            bottom = 12.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    DeviceInfoHeader(
                        deviceName = deviceName,
                        batteryLevel = batteryLevel,
                        macAddress = macAddress,
                        rssi = rssi,
                        canShowAddress = true,
                        showBatteryBadge = true
                    )

                    BaseButton(
                        text = "해제",
                        onClick = onDisconnectClick,
                        style = ButtonStyle.ERROR,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    )

                    HorizontalDivider(
                        modifier = Modifier.fillMaxWidth(),
                        thickness = 1.dp,
                        color = MaterialTheme.customColors.divider
                    )

                    SettingLabel(
                        label = "디바이스 정보",
                        description = "기기의 정보를 확인",
                        onClick = onDeviceInfoClick
                    )

                    HorizontalDivider(
                        modifier = Modifier.fillMaxWidth(),
                        thickness = 1.dp,
                        color = MaterialTheme.customColors.divider
                    )

                    // 알림 기능(CALL/SMS Event)은 debug 빌드에서만 노출한다 (release/releaseTest 는 알림 접근 서비스를 선언하지 않아 동작하지 않음)
                    if (BuildConfig.DEBUG) {
                        SettingToggleItem(
                            label = "CALL Event",
                            description = "전화벨이 울릴 때 특정 이팩트를 전달",
                            checked = callEventEnabled,
                            onCheckedChange = onCallEventToggle
                        )

                        HorizontalDivider(
                            modifier = Modifier.fillMaxWidth(),
                            thickness = 1.dp,
                            color = MaterialTheme.customColors.divider
                        )

                        SettingToggleItem(
                            label = "SMS Event",
                            description = "SMS 수신 시 특정 이팩트를 전달",
                            checked = smsEventEnabled,
                            onCheckedChange = onSmsEventToggle
                        )

                        HorizontalDivider(
                            modifier = Modifier.fillMaxWidth(),
                            thickness = 1.dp,
                            color = MaterialTheme.customColors.divider
                        )
                    }

                    // BLE 모드 응원봉(FF09 지원)에서만 보인다. 중계기·구형 펌웨어(미지원)에서는 메뉴 자체를 숨긴다.
                    if (broadcastingSupported) {
                        SettingToggleItem(
                            label = "Broadcasting Mode",
                            description = "연결된 주변 응원봉에 신호를 전파해 함께 동작",
                            checked = broadcastingEnabled,
                            onCheckedChange = onBroadcastingToggle
                        )

                        HorizontalDivider(
                            modifier = Modifier.fillMaxWidth(),
                            thickness = 1.dp,
                            color = MaterialTheme.customColors.divider
                        )
                    }

                    SettingLabel(
                        label = "FIND",
                        description = "연결한 기기에 특정 이펙트를 전달하여 기기 찾기",
                        onClick = onFindClick
                    )

                    HorizontalDivider(
                        modifier = Modifier.fillMaxWidth(),
                        thickness = 1.dp,
                        color = MaterialTheme.customColors.divider
                    )

                    SettingLabel(
                        label = "그룹 배정",
                        description = if (isGroupEffectAllowed)
                            "그룹 색상을 방송하여 응원봉을 그룹에 배정"
                        else
                            "BLE Only 모드에서는 지원하지 않는 기능입니다",
                        enabled = isGroupEffectAllowed,
                        onClick = onGroupAssignClick
                    )

                    HorizontalDivider(
                        modifier = Modifier.fillMaxWidth(),
                        thickness = 1.dp,
                        color = MaterialTheme.customColors.divider
                    )

                    if (rfChannelSupported) {
                        SettingLabel(
                            label = "RF 채널",
                            description = "이 기기의 802.15.4 채널을 확인하고 바꿉니다",
                            enabled = !isOtaInProgress,
                            onClick = onRfChannelClick
                        )
                        HorizontalDivider(
                            modifier = Modifier.fillMaxWidth(),
                            thickness = 1.dp,
                            color = MaterialTheme.customColors.divider
                        )
                    }

                    if (rfBroadcastSupported) {
                        SettingLabel(
                            label = "응원봉 채널 변경 발송",
                            description = "중계기를 통해 응원봉 채널을 한꺼번에 바꿉니다",
                            enabled = !isOtaInProgress,
                            onClick = onRfBroadcastClick
                        )
                        HorizontalDivider(
                            modifier = Modifier.fillMaxWidth(),
                            thickness = 1.dp,
                            color = MaterialTheme.customColors.divider
                        )
                    }

                    // 어플리케이션 제어 해제(FF0A SHOW_EXIT, 펌웨어 2.200+). 항상 보이지만 미지원 기기는 경고 후 막는다.
                    SettingLabel(
                        label = "어플리케이션 제어 해제",
                        description = "신호가 닿는 모든 응원봉의 앱 제어 상태를 해제하고 버튼 입력을 다시 허용",
                        enabled = !isOtaInProgress,
                        onClick = onReleaseAppControlClick
                    )

                    HorizontalDivider(
                        modifier = Modifier.fillMaxWidth(),
                        thickness = 1.dp,
                        color = MaterialTheme.customColors.divider
                    )

                    // 복구 불가 동작이라 확인 다이얼로그를 거친다. 미지원 기기는 그 전에 경고 후 막는다.
                    SettingLabel(
                        label = "SYSTEM OFF",
                        description = "신호가 닿는 모든 응원봉의 전원을 끔 (앱에서 다시 켤 수 없음)",
                        enabled = !isOtaInProgress,
                        onClick = onSystemOffClick
                    )

                    HorizontalDivider(
                        modifier = Modifier.fillMaxWidth(),
                        thickness = 1.dp,
                        color = MaterialTheme.customColors.divider
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SettingLabel(
                                label = "OTA",
                                description = if (isOtaInProgress)
                                    "펌웨어 업데이트 중 ($otaProgress%)"
                                else
                                    "펌웨어 파일을 골라 업데이트",
                                modifier = Modifier.weight(1f)
                            )
                            CustomChip(
                                text = if (isOtaInProgress) "OTA중지" else "업데이트",
                                onClick = if (isOtaInProgress) onAbortOta else onOtaUpdateClick,
                                containerColor = if (isOtaInProgress)
                                    MaterialTheme.colorScheme.error
                                else
                                    MaterialTheme.customColors.primaryContainer,
                                contentColor = if (isOtaInProgress)
                                    MaterialTheme.colorScheme.onError
                                else
                                    MaterialTheme.customColors.onSurface
                            )
                        }
                        if (isOtaInProgress) {
                            CommonProgressBar(
                                progress = otaProgress / 100f,
                                modifier = Modifier.fillMaxWidth(),
                                height = 2.dp
                            )
                        }
                    }
                }
            }

        }
    }
}
