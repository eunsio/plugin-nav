package io.github.eunsio.nav;

import org.springframework.stereotype.Component;
import run.halo.app.extension.Scheme;
import run.halo.app.extension.SchemeManager;
import run.halo.app.plugin.BasePlugin;
import run.halo.app.plugin.PluginContext;

/**
 * 插件入口：启动时注册 NavConfig 自定义模型，停止时注销。
 */
@Component
public class NavPlugin extends BasePlugin {

    private final SchemeManager schemeManager;

    public NavPlugin(PluginContext pluginContext, SchemeManager schemeManager) {
        super(pluginContext);
        this.schemeManager = schemeManager;
    }

    @Override
    public void start() {
        schemeManager.register(NavConfig.class);
    }

    @Override
    public void stop() {
        schemeManager.unregister(Scheme.buildFromType(NavConfig.class));
    }
}
