package kohgylw.kiftd.printer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import kohgylw.kiftd.ui.module.*;
import kohgylw.kiftd.server.util.*;

public class Printer
{
    public static Printer instance;
    private static boolean isUIModel;
    private static ServerUIModule sum;
    // 最近服务器输出信息（内存环形缓冲），供网页管理后台查看“服务器输出”
    private static final int MAX_MESSAGES = 300;
    private static final ArrayDeque<String> MESSAGES = new ArrayDeque<>();
    private static volatile String lastMessage = "";

    public static void init(final boolean isUIModel) {
        Printer.instance = new Printer();
        if (isUIModel) {
            try {
				Printer.sum = ServerUIModule.getInsatnce();
				Printer.isUIModel = isUIModel;
			} catch (Exception e) {
				System.out.println("错误：无法以UI模式输出信息，自动切换至命令模式输出。详细信息："+e);
			}
        }
    }

    public void print(final String context) {
        if (context == null) {
            return;
        }
        final String time = ServerTimeUtil.accurateToSecond();
        final String line = "[" + time + "] " + context;
        lastMessage = line;
        synchronized (MESSAGES) {
            MESSAGES.addLast(line);
            while (MESSAGES.size() > MAX_MESSAGES) {
                MESSAGES.removeFirst();
            }
        }
        if (Printer.instance != null) {
            if (Printer.isUIModel && Printer.sum != null) {
                Printer.sum.printMessage(context);
            }
            else {
                System.out.println(line);
            }
        }
    }

    /**
     * 获取最近若干条服务器输出信息（旧到新）。
     */
    public static List<String> recentMessages(final int max) {
        synchronized (MESSAGES) {
            List<String> all = new ArrayList<>(MESSAGES);
            if (max <= 0 || all.size() <= max) {
                return all;
            }
            return new ArrayList<>(all.subList(all.size() - max, all.size()));
        }
    }

    /**
     * 最近一条输出（用于轻量状态展示）。
     */
    public static String lastMessage() {
        return lastMessage;
    }
}
