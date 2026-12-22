package city.jiujiu.tool.kit;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;
class ClaimWindowTest {
 @Test void absoluteShanghaiCutoffIsExclusive() {
  var end=ClaimWindow.parse("2026-12-11T00:00:00+08:00");
  assertEquals(Instant.parse("2026-12-10T16:00:00Z"),end);
  assertFalse(ClaimWindow.expired(end,end.minusNanos(1)));
  assertTrue(ClaimWindow.expired(end,end));
  assertTrue(ClaimWindow.expired(end,end.plusSeconds(86400)));
 }
 @Test void noImplicitTimezoneOrInvalidDeadline() {
  assertThrows(IllegalArgumentException.class,()->ClaimWindow.parse("2026-12-11 00:00:00"));
  assertNull(ClaimWindow.parse(""));
  assertFalse(ClaimWindow.expired(null,Instant.now()));
 }
}
