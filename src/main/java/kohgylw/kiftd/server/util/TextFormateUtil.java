package kohgylw.kiftd.server.util;

import java.util.regex.*;

public class TextFormateUtil
{
    private static TextFormateUtil tfu;
    
    public static TextFormateUtil instance() {
        return TextFormateUtil.tfu;
    }
    
    private static final Pattern ILLEGAL_NAME_CHARS = Pattern.compile("[|\\\\/*<>\"?:\\x00-\\x1F\\x7F]");

    public static final int MAX_NAME_LENGTH = 255;

    /**
     * 统一名称安全规则：非空、非纯空白、不超过255字符、不含路径分隔符/控制字符/Windows非法字符。
     * （与重命名、新建文件夹、上传、分片上传共用同一规则，避免出现“能上传不能重命名”或路径穿越/ZIP Slip/日志注入）
     */
    private boolean safeName(final String name) {
        return name != null && name.length() <= MAX_NAME_LENGTH && !name.trim().isEmpty()
                && !ILLEGAL_NAME_CHARS.matcher(name).find();
    }

    public boolean matcherFolderName(final String folderName) {
        return safeName(folderName);
    }

    public boolean matcherFileName(final String fileName) {
        return safeName(fileName);
    }
    
    /**
	 * 
	 * <h2>判断字符串中是否含有转义符</h2>
	 * <p>
	 * 该方法主要用于避免Gson在处理含有正斜杠的字符串时会出现“重复转义”的问题。
	 * 举例来说，如果转义字符串"{foo:\"\\bar\"}"，正常情况下，应解析出foo字段的值为“\bar”，
	 * 但实际上Gson会将字符串中的正斜杠也视为转义，结果就会导致解析异常。解决方法很简单，先用这个
	 * 方法判断一下字符串中是否含有转义符，然后再决定是解析即可。
	 * </p>
	 * @author 青阳龙野(kohgylw)
	 * @param in java.lang.String 输入字符串
	 * @return boolean 判断结果，若包含转义符正斜杠则返回true
	 */
	public boolean hasEscapes(String in) {
		return in.indexOf("\\") >= 0;
	}
    
    static {
        TextFormateUtil.tfu = new TextFormateUtil();
    }
}
