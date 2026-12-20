package io.github.eunsio.nav;

/**
 * 配置校验失败（对应 HTTP 400）。
 */
public class NavValidationException extends RuntimeException {

    public NavValidationException(String message) {
        super(message);
    }
}
