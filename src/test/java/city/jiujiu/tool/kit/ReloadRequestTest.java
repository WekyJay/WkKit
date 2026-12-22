package city.jiujiu.tool.kit;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ReloadRequestTest {
    @Test void acceptsLifecycleWithAliasesAndNamespaceWithoutRewritingLabel() {
        for(String label:new String[]{"plugman","plm","plugmanx:plugman","plugmanx:plm"})
            for(String action:new String[]{"reload","unload","disable","restart"}) {
                var request=ReloadRequest.parse(" /"+label+" "+action+" JiuJiuTool ");
                assertNotNull(request);assertEquals(label,request.label());
                assertArrayEquals(new String[]{action,"JiuJiuTool"},request.arguments());
            }
    }
    @Test void rejectsOtherTargetsExtraArgumentsAndNonLifecycleCommands() {
        for(String command:new String[]{"plugman reload all","plugman reload JiuJiuLib","plugman reload JiuJiuTool extra","plugman info JiuJiuTool","plugman","","/kit reload"})
            assertNull(ReloadRequest.parse(command),command);
        assertNull(ReloadRequest.parse(null));
    }
    @Test void normalizesActionAndTargetCaseWithoutTrustingCommandOwner() {
        assertEquals("reload",ReloadRequest.parse("PLM RELOAD jiujiutool").action());
        // Parser does not grant authority: HotReload verifies the actual PluginCommand owner and permissions.
        assertNotNull(ReloadRequest.parse("other reload JiuJiuTool"));
    }
}
