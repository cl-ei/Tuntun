package com.madliar.tuntun

/**
 * 全局配置。
 *
 * 初期后端地址直接写死在这里；等壳跑通、功能稳定后，
 * 再考虑把它搬到设置页里由用户修改。
 */
object AppConfig {
    const val BASE_URL: String = "https://nas.madliar.com:44444"
    const val VERSION_NAME: String = "0.1.0"
    const val VERSION_CODE: Int = 1
}
