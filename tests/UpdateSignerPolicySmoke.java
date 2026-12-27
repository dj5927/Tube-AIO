package com.tubeaio.personal;
import java.util.Set;
public final class UpdateSignerPolicySmoke {
 private static void check(boolean yes){if(!yes)throw new AssertionError();}
 public static void main(String[] args){
  var real=Set.of("7f871ac82963040e419be4c71b5d8815fc5bdd3ae5bf89acf1e22d24b30e9823");
  var other=Set.of("other");
  check(UpdateSignerPolicy.matches(real,real,false));
  check(UpdateSignerPolicy.matches(real,real,true));
  check(!UpdateSignerPolicy.matches(real,other,false));
  check(!UpdateSignerPolicy.matches(real,other,true));
  check(!UpdateSignerPolicy.matches(other,other,true));
  check(!UpdateSignerPolicy.matches(null,real,true));
  check(!UpdateSignerPolicy.matches(Set.of(),Set.of(),false));
  check(!UpdateSignerPolicy.matches(real,Set.of(real.iterator().next(),"extra"),true));
  System.out.println("PASS strict signer equality and pinned legacy compatibility");
 }
}
