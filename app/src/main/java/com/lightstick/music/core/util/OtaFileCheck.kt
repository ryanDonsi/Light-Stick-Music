package com.lightstick.music.core.util

import com.lightstick.device.FirmwareVersion

/**
 * 펌웨어 파일이 연결된 기기에 맞는지 확인한다 (BLE 규격 v2.3 §4.9.5-1, §4.9.7).
 *
 * 중계기(RL)와 리피터(RP) 이미지는 같은 키로 서명되어 기기가 잘못된 파일을 거부하지 않고, 이미지 안에도
 * RL/RP 표시가 없다. 그래서 규격이 권하는 배포 파일 이름 `GlowSync_RL_2.3.1.bin` / `GlowSync_RP_2.3.1.bin`
 * 의 대상·버전을 기기 이름 접미사(… RL / … RP)와 이미지 헤더 버전에 대조한다.
 * 이름을 잘못 바꾼 파일까지 막지는 못한다.
 */
object OtaFileCheck {

    /** 업데이트 대상 종류. RL/RP 는 SMP(MCUboot) 이미지, WAND 는 Telink 이미지를 쓴다. */
    enum class Target { RL, RP, WAND }

    sealed class Issue {
        /** 중계기·리피터인데 MCUboot 이미지(서명된 .bin)가 아니다 — 응원봉 파일 등 */
        object NotRelayImage : Issue()
        /** 응원봉인데 중계기·리피터용(MCUboot) 이미지다 */
        object RelayImageForWand : Issue()
        /** 파일 이름의 대상(RL/RP)이 기기와 다르다 */
        data class TargetMismatch(val file: Target, val device: Target) : Issue()
        /** 파일 이름의 버전과 이미지 헤더의 버전이 다르다 (이름만 바뀐 파일) */
        data class NameVersionMismatch(val name: String, val image: String) : Issue()
    }

    data class Result(
        /** 진행하면 안 되는 문제. null 이면 진행 가능 */
        val blocking: Issue?,
        /** 중계기·리피터인데 파일 이름에 RL/RP 가 없어 대상을 확인하지 못했다 (경고만) */
        val targetUnverified: Boolean,
        /** 비교에 쓸 파일 버전 (중계기·리피터는 이미지 헤더 버전) */
        val fileVersion: String?
    )

    private val NAME_TARGET = Regex("""(?i)(?:^|[^A-Za-z])(RL|RP)(?:[^A-Za-z]|$)""")
    private val NAME_VERSION = Regex("""(\d+)\.(\d+)\.(\d+)""")

    /** 기기 이름 접미사로 종류를 정한다: "GlowSync1234 RL" → RL, "… RP" → RP, "…GL"/"…LS" → WAND */
    fun deviceTarget(deviceName: String?): Target? {
        val n = deviceName?.trim()?.uppercase() ?: return null
        return when {
            n.endsWith("RL") -> Target.RL
            n.endsWith("RP") -> Target.RP
            n.endsWith("GL") || n.endsWith("LS") -> Target.WAND
            else -> null
        }
    }

    /** 파일 이름의 RL/RP (확장자 앞까지). 없으면 null */
    fun fileTarget(fileName: String?): Target? {
        val base = fileName?.substringBeforeLast('.') ?: return null
        return when (NAME_TARGET.find(base)?.groupValues?.get(1)?.uppercase()) {
            "RL" -> Target.RL
            "RP" -> Target.RP
            else -> null
        }
    }

    /** 파일 이름의 첫 번째 x.y.z 버전. 없으면 null */
    fun fileNameVersion(fileName: String?): FirmwareVersion? =
        fileName?.let { NAME_VERSION.find(it)?.value }?.let { FirmwareVersion.parse(it) }

    /**
     * @param fileName 사용자가 고른 파일 이름 (없으면 null)
     * @param deviceName 연결된 기기의 광고 이름
     * @param isSmpDevice 기기가 SMP(중계기·리피터) 방식인가 — SDK `OtaManager.detectOtaType` 또는 이름으로 판단
     * @param imageVersion SDK `OtaManager.readImageVersion(bytes)` — MCUboot 이미지가 아니면 null
     * @param fallbackVersion 응원봉 파일에서 읽은 버전 (FirmwareVersionParser.parseFromBytes)
     */
    fun check(
        fileName: String?,
        deviceName: String?,
        isSmpDevice: Boolean,
        imageVersion: FirmwareVersion?,
        fallbackVersion: String?
    ): Result {
        val nameTarget = fileTarget(fileName)
        if (!isSmpDevice) {
            val blocking = when {
                imageVersion != null || nameTarget != null -> Issue.RelayImageForWand
                else -> null
            }
            return Result(blocking, targetUnverified = false, fileVersion = fallbackVersion)
        }
        if (imageVersion == null) return Result(Issue.NotRelayImage, targetUnverified = false, fileVersion = null)
        val devTarget = deviceTarget(deviceName)
        val nameVersion = fileNameVersion(fileName)
        val blocking = when {
            nameTarget != null && devTarget != null && devTarget != Target.WAND && nameTarget != devTarget ->
                Issue.TargetMismatch(nameTarget, devTarget)
            nameVersion != null && nameVersion != imageVersion ->
                Issue.NameVersionMismatch(nameVersion.toString(), imageVersion.toString())
            else -> null
        }
        return Result(blocking, targetUnverified = nameTarget == null, fileVersion = imageVersion.toString())
    }
}
