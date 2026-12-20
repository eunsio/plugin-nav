package io.github.eunsio.nav;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import run.halo.app.extension.Scheme;
import run.halo.app.extension.SchemeManager;
import run.halo.app.plugin.PluginContext;

class NavPluginTest {

    @Test
    void namespaceIsOwnedByDeveloper() {
        assertEquals("eunsio.github.io", NavConfig.GROUP);
        assertFalse(NavConfig.GROUP.startsWith("run.halo"));
        assertFalse(NavConfig.GROUP.endsWith(".halo.run"));
        assertEquals("console.api.eunsio.github.io", NavConsoleEndpoint.GROUP);
        assertEquals("/apis/console.api.eunsio.github.io/v1alpha1", NavRender.CONSOLE_API_BASE);
        assertFalse(NavPlugin.class.getName().startsWith("run.halo."));
    }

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
