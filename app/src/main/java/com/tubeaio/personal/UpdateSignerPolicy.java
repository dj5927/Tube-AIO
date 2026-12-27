package com.tubeaio.personal;

import java.util.Set;

/** Compatibility path must still match the real release certificate. */
final class UpdateSignerPolicy {
 private static final String RELEASE="7f871ac82963040e419be4c71b5d8815fc5bdd3ae5bf89acf1e22d24b30e9823";
 private UpdateSignerPolicy(){}
 static boolean matches(Set<String> installed,Set<String> candidate,boolean legacy){
  if(installed==null||candidate==null||installed.isEmpty()||!installed.equals(candidate))return false;
  return !legacy||installed.equals(java.util.Collections.singleton(RELEASE));
 }
}
