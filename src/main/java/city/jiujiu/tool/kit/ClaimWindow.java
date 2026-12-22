package city.jiujiu.tool.kit;
import java.time.*;
/** Absolute, explicit-offset exclusive end; no per-login sliding window. */
public final class ClaimWindow {
 private ClaimWindow() {}
 public static Instant parse(String value) {
  if(value==null||value.isBlank()) return null;
  try {return OffsetDateTime.parse(value).toInstant();}
  catch(java.time.format.DateTimeParseException e) {throw new IllegalArgumentException("ClaimUntil须为带时区的ISO时间，例如2026-12-11T00:00:00+08:00",e);}
 }
 public static boolean expired(Instant end,Instant now) {return end!=null&&!now.isBefore(end);}
}
