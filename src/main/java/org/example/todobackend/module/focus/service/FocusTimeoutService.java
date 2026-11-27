package org.example.todobackend.module.focus.service;

/**
 * 心跳超时处理服务。每个会话独立事务，由扫描任务调用。
 */
public interface FocusTimeoutService {

    /**
     * 重新校验并将会话置为 timeout；不结算、不更新任务。
     *
     * @return 是否实际改变了状态
     */
    boolean timeoutIfStale(String sessionId, java.time.LocalDateTime now);
}
