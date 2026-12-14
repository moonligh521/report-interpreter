package com.moonligh.report.domain.parse;

import java.util.Locale;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;

/**
 * 上传文件安全校验：MIME 与魔数必须一致，限制大小，拒绝空文件。
 */
public final class UploadGuard {

    private UploadGuard() {
    }

    /** 校验通过时返回文件种类。 */
    public static Kind check(
            String fileName, String contentType, byte[] content, long maxBytes, boolean allowTextFixture) {
        // 空文件拒绝
        if (content == null || content.length == 0) {
            // 抛出文件不能为空
            throw new BusinessException(ErrorCode.PARAM_INVALID, "文件不能为空");
        }
        // 超过字节上限则拒绝
        if (content.length > maxBytes) {
            // 抛出超过大小上限
            throw new BusinessException(ErrorCode.PARAM_INVALID, "文件超过大小上限");
        }
        // 取出声明的媒体类型
        String mime = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT).split(";")[0].strip();
        // 文本样例走单独校验
        if (isTextFixture(fileName, mime)) {
            // 校验文本样例
            return checkText(allowTextFixture, content);
        }
        // 按声明类型核对文件头
        return switch (mime) {
            // PDF 核对文件头
            case "application/pdf" -> requireMagic(startsWith(content, '%', 'P', 'D', 'F', '-'), Kind.PDF);
            // PNG 核对文件头
            case "image/png" -> requireMagic(
                    startsWith(content, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A), Kind.IMAGE);
            // JPEG 核对文件头
            case "image/jpeg", "image/jpg" -> requireMagic(startsWith(content, 0xFF, 0xD8, 0xFF), Kind.IMAGE);
            // 其余类型拒绝
            default -> throw new BusinessException(ErrorCode.PARAM_INVALID, "不支持的文件类型");
        };
    }

    /** 是否约定的文本样例。 */
    private static boolean isTextFixture(String fileName, String mime) {
        // 文件名转成小写
        String name = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        // 纯文本或约定后缀算样例
        return "text/plain".equals(mime)
                || name.endsWith(".lab.txt")
                || name.endsWith(".checkup.txt")
                || name.endsWith(".ecg.txt")
                || name.endsWith(".us.txt");
    }

    /** 校验允许的文本样例。 */
    private static Kind checkText(boolean allowTextFixture, byte[] content) {
        // 未允许文本样例则拒绝
        if (!allowTextFixture) {
            // 抛出类型不支持
            throw new BusinessException(ErrorCode.PARAM_INVALID, "不支持的文件类型");
        }
        // 逐字节检查空字节
        for (byte b : content) {
            // 含空字节则拒绝
            if (b == 0) {
                // 抛出含非法字节
                throw new BusinessException(ErrorCode.PARAM_INVALID, "文本文件含非法字节");
            }
        }
        // 通过则记为文本样例
        return Kind.TEXT_FIXTURE;
    }

    /** 魔数相符才接受该种类。 */
    private static Kind requireMagic(boolean ok, Kind kind) {
        // 魔数不符则拒绝
        if (!ok) {
            // 抛出内容与类型不符
            throw new BusinessException(ErrorCode.PARAM_INVALID, "文件内容与声明类型不符");
        }
        // 返回文件种类
        return kind;
    }

    /** 文件头是否等于给定魔数。 */
    private static boolean startsWith(byte[] content, int... magic) {
        // 内容比魔数短则不匹配
        if (content.length < magic.length) {
            // 长度不够
            return false;
        }
        // 逐字节比对魔数
        for (int i = 0; i < magic.length; i++) {
            // 有字节不同则不匹配
            if ((content[i] & 0xFF) != magic[i]) {
                // 这一字节不符
                return false;
            }
        }
        // 魔数全部吻合
        return true;
    }

    /** 文件种类。 */
    public enum Kind {
        /** PDF 文件。 */
        PDF,
        /** 图片文件。 */
        IMAGE,
        /** 测试用的纯文本样例。 */
        TEXT_FIXTURE
    }
}