package com.foodfactory.erp.controller;
import org.springframework.web.bind.annotation.*;import org.springframework.security.core.Authentication;import java.util.*;
@RestController @RequestMapping("/api")
public class HealthController {
 @GetMapping("/health") public Map<String,Object> health(){return Map.of("status","UP","application","FoodFlow ERP","version","3.0.0");}
 @GetMapping("/me") public Map<String,Object> me(Authentication auth){return Map.of("username",auth.getName(),"roles",auth.getAuthorities().stream().map(a->a.getAuthority()).toList());}
}
