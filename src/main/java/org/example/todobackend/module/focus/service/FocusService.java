package org.example.todobackend.module.focus.service;

import org.example.todobackend.module.focus.dto.ActiveFocusResponse;
import org.example.todobackend.module.focus.dto.FocusSessionResponse;
import org.example.todobackend.module.focus.dto.FocusStartRequest;

/**
 * 专注模式业务接口。
 */
public interface FocusService {

    FocusSessionResponse start(String userId, FocusStartRequest request);

    ActiveFocusResponse getActive(String userId);

    FocusSessionResponse heartbeat(String userId, String sessionId);

    FocusSessionResponse pause(String userId, String sessionId);

    FocusSessionResponse resume(String userId, String sessionId);

    FocusSessionResponse terminate(String userId, String sessionId);

    FocusSessionResponse complete(String userId, String sessionId);
}
