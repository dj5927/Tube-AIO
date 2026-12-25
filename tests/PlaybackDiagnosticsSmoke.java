package com.tubeaio.personal;
import java.util.*;
public final class PlaybackDiagnosticsSmoke {
 private static void check(boolean yes,String label){if(!yes)throw new AssertionError(label);}
 public static void main(String[] args){
  long now=1_800_000_000_000L;
  check(PlaybackDiagnosticPolicy.remaining("https://example.test/v?expire=1800000060&secret=hidden",now).equals("60"),"query expiry");
  check(PlaybackDiagnosticPolicy.remaining("https://example.test/expire/1799999990/path",now).equals("-10"),"expired path");
  check(PlaybackDiagnosticPolicy.remaining("https://example.test/v?signature=hidden",now).equals("unknown"),"missing expiry");
  check(PlaybackDiagnosticPolicy.remaining(null,now).equals("absent"),"absent stream");
  StringBuilder s=new StringBuilder().append(now-PlaybackDiagnosticPolicy.RETENTION_MS-1).append("|old\n");
  for(int i=0;i<605;i++)s.append(now).append("|event ").append(i).append('\n');
  var rows=PlaybackDiagnosticPolicy.retained(s.toString(),now);
  check(rows.size()==600&&rows.get(0).endsWith("event 5")&&rows.get(599).endsWith("event 604"),"bounded recent log");
  check(PlaybackDiagnosticPolicy.retained((now-PlaybackDiagnosticPolicy.RETENTION_MS-1)+"|old\n"+now+"|new",now).size()==1,"24-hour expiry");
  System.out.println("PASS numeric expiry metadata, 24h retention and bounded events");
 }
}
