package com.foodfactory.erp.util;
import java.math.*;import java.time.*;import java.util.*;
public final class Values {
 private Values(){}
 public static BigDecimal bd(Object o){if(o==null||o.toString().isBlank())return BigDecimal.ZERO;try{return new BigDecimal(o.toString()).setScale(4,RoundingMode.HALF_UP);}catch(NumberFormatException e){throw new IllegalArgumentException("Invalid numeric value: "+o);}}
 public static BigDecimal money(BigDecimal v){return v.setScale(2,RoundingMode.HALF_UP);}
 public static int integer(Object o,int fallback){return o==null?fallback:Integer.parseInt(o.toString());}
 public static String str(Object o,String fallback){return o==null?fallback:o.toString();}
 public static LocalDate date(Object o){return o==null||o.toString().isBlank()?LocalDate.now():LocalDate.parse(o.toString());}
 public static BigDecimal percent(BigDecimal actual,BigDecimal planned){if(planned.signum()==0)return BigDecimal.ZERO;return actual.subtract(planned).multiply(new BigDecimal("100")).divide(planned,3,RoundingMode.HALF_UP);}
 public static Map<String,Object> map(Object... pairs){Map<String,Object> m=new LinkedHashMap<>();for(int i=0;i<pairs.length;i+=2)m.put((String)pairs[i],pairs[i+1]);return m;}
}
