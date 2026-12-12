package clre20.antiAFK.afk;

/**
 * 單一玩家的處置狀態（只在主執行緒讀寫）。最後活動時間由 {@link AfkTracker} 記錄。
 */
final class AfkState {

    enum Stage {
        /** 正常 */
        NORMAL,
        /** 已預警，等待執行指令 */
        WARNED,
        /** 已執行過指令 */
        PUNISHED
    }

    Stage stage = Stage.NORMAL;
    /** 進入目前階段的時間 */
    long stageStart;
    /** 下次重複執行的時間 */
    long nextRepeatAt = Long.MAX_VALUE;
    /** 預警時使用的掛機時間（在可掛機區判斷是否恢復活動用） */
    long windowMs;
    /** 行為偵測上次的結果與下次重新判斷的時間（每幾秒判斷一次就好） */
    boolean patternAfk;
    long patternNextAt;
    /** 抽查通過後到這個時間前不再因行為偵測處置；抽查失敗後到這個時間前不再抽查 */
    long challengePassedUntil;
    long challengeFailedUntil;

    void reset() {
        stage = Stage.NORMAL;
        stageStart = 0L;
        nextRepeatAt = Long.MAX_VALUE;
    }
}
