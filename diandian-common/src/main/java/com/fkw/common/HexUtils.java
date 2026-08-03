package com.fkw.common;

/**
 * 字节数组与十六进制字符串转换工具
 */
public final class HexUtils {

    private HexUtils() {
        // 工具类，禁止实例化
    }

    /**
     * 字节数组转十六进制字符串（大写，空格分隔）
     *
     * @param bytes 字节数组
     * @return 十六进制字符串，如 "0A 1B 2C"，输入为 null 时返回 "null"
     */
    public static String bytesToHex(byte[] bytes) {
        if (bytes == null) return "null";
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format("%02X ", b));
        return sb.toString().trim();
    }
}
