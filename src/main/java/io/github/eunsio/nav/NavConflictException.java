package io.github.eunsio.nav;

/**
 * 保存时发现版本冲突（对应 HTTP 409），state 为服务器上的最新配置。
 */
public class NavConflictException extends RuntimeException {

    private final NavConfig.Spec state;

    public NavConflictException(String message, NavConfig.Spec state) {
        super(message);
        this.state = state;
    }

    public NavConfig.Spec getState() {
        return state;
    }
}
