package ch.zako.cheathunter.paper.platform;

public class Background {
    public static void run(Runnable task) {
        Thread.ofVirtual().name("CheatHunter background").start(task);
    }
}
