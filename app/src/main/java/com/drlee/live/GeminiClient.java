package com.drlee.live;
import org.json.*;
import android.util.Base64;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
final class GeminiClient {
 static java.util.List<String> listModels(String key) throws Exception {
  java.util.TreeSet<String> names=new java.util.TreeSet<>(); String token="";
  for(int page=0;page<20;page++){
   String url="https://generativelanguage.googleapis.com/v1beta/models?pageSize=100"+(token.isEmpty()?"":"&pageToken="+URLEncoder.encode(token,"UTF-8"));
   HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
   try {c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(20000);c.setRequestProperty("x-goog-api-key",key);
    int status=c.getResponseCode();if(status!=200)throw new IOException("HTTP "+status+" — API 키 및 연결 확인");
    ByteArrayOutputStream bytes=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){bytes.write(buf,0,n);if(bytes.size()>2000000)throw new IOException("응답 크기 초과");}}
    JSONObject response=new JSONObject(bytes.toString("UTF-8"));JSONArray models=response.optJSONArray("models");
    if(models!=null)for(int i=0;i<models.length();i++){JSONObject m=models.getJSONObject(i);String name=m.optString("name");JSONArray methods=m.optJSONArray("supportedGenerationMethods");boolean generate=false;if(methods!=null)for(int j=0;j<methods.length();j++)if("generateContent".equals(methods.optString(j)))generate=true;
     if(name.startsWith("models/gemini-")&&generate){String id=name.substring(7);String lower=id.toLowerCase(java.util.Locale.ROOT);if(id.matches("[A-Za-z0-9._-]+")&&!lower.matches(".*(tts|image|embedding|live|audio|robotics|computer-use|aqa|research).*"))names.add(id);}}
    token=response.optString("nextPageToken", "");if(token.isEmpty())break;
   }finally{c.disconnect();}
  }return new java.util.ArrayList<>(names);
 }
 static String analyze(String key,String model,String prompt,byte[] jpeg) throws Exception {
  return request(key,model,prompt,null,jpeg);
 }
 static String request(String key,String model,String prompt,byte[] wav,byte[] jpeg) throws Exception {
  if(!model.matches("[A-Za-z0-9._-]+")) throw new IOException("모델 ID 확인");
  JSONArray input=new JSONArray().put(new JSONObject().put("text",prompt));
  if(wav!=null)input.put(new JSONObject().put("inlineData",new JSONObject().put("mimeType","audio/wav").put("data",Base64.encodeToString(wav,Base64.NO_WRAP))));
  if(jpeg!=null)input.put(new JSONObject().put("inlineData",new JSONObject().put("mimeType","image/jpeg").put("data",Base64.encodeToString(jpeg,Base64.NO_WRAP))));
  JSONObject body=new JSONObject().put("contents",new JSONArray().put(new JSONObject().put("parts",input))).put("generationConfig",new JSONObject().put("maxOutputTokens",1024));
  HttpURLConnection c=(HttpURLConnection)new URL("https://generativelanguage.googleapis.com/v1beta/models/"+model+":generateContent").openConnection();
  try { c.setInstanceFollowRedirects(false); c.setConnectTimeout(15000); c.setReadTimeout(60000); c.setRequestMethod("POST"); c.setDoOutput(true); c.setRequestProperty("Content-Type","application/json"); c.setRequestProperty("x-goog-api-key",key); try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
   int status=c.getResponseCode(); if(status!=200) throw new IOException("HTTP "+status+(status==429?" — 무료 한도/요청 제한 확인":status==404?" — 모델 ID 확인":status==403||status==400?" — API 키/프로젝트 설정 확인":""));
   ByteArrayOutputStream bytes=new ByteArrayOutputStream(); try(InputStream in=c.getInputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){bytes.write(buf,0,n);if(bytes.size()>2000000)throw new IOException("응답 크기 초과");}}
   JSONObject response=new JSONObject(bytes.toString("UTF-8")); JSONArray candidates=response.optJSONArray("candidates"); if(candidates==null||candidates.length()==0)throw new IOException("응답 없음 또는 안전 필터"); JSONArray parts=candidates.getJSONObject(0).getJSONObject("content").getJSONArray("parts"); StringBuilder text=new StringBuilder(); for(int i=0;i<parts.length();i++){JSONObject part=parts.getJSONObject(i);if(!part.optBoolean("thought"))text.append(part.optString("text", ""));} if(text.toString().trim().isEmpty())throw new IOException("텍스트 응답 없음"); return text.toString().trim();
  } finally {c.disconnect();}
 }
}
