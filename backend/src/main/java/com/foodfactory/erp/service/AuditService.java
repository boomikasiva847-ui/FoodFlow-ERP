package com.foodfactory.erp.service;
import com.fasterxml.jackson.core.JsonProcessingException;import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;import org.springframework.security.core.Authentication;import org.springframework.stereotype.Service;
@Service
public class AuditService {
 private final JdbcTemplate db; private final ObjectMapper mapper;
 public AuditService(JdbcTemplate db,ObjectMapper mapper){this.db=db;this.mapper=mapper;}
 public void log(Authentication auth,String action,String entity,Object id,Object before,Object after){
  try { db.update("insert into audit_logs(username,action,entity,entity_id,before_data,after_data) values(?,?,?,?,cast(? as jsonb),cast(? as jsonb))",
    auth==null?"system":auth.getName(),action,entity,id==null?null:String.valueOf(id),json(before),json(after)); }
  catch(RuntimeException ex){throw ex;}
 }
 private String json(Object value){try{return value==null?"{}":mapper.writeValueAsString(value);}catch(JsonProcessingException e){return "{}";}}
}
