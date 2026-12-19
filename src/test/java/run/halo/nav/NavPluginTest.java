package run.halo.nav;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import run.halo.app.extension.Scheme;
import run.halo.app.extension.SchemeManager;
import run.halo.app.plugin.PluginContext;

class NavPluginTest {

    @Test
    void registersAndUnregistersNavConfigScheme() {
        PluginContext context = mock(PluginContext.class);
        SchemeManager schemeManager = mock(SchemeManager.class);
        NavPlugin plugin = new NavPlugin(context, schemeManager);

        plugin.start();
        plugin.stop();

        verify(schemeManager).register(NavConfig.class);
        verify(schemeManager).unregister(any(Scheme.class));
    }
}
