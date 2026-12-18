package com.example.client.setting;
import com.google.gson.JsonArray; import com.google.gson.JsonElement;
import java.util.ArrayList; import java.util.LinkedHashSet; import java.util.List; import java.util.Objects; import java.util.Set;
/** Multiple selections from a fixed option set. */
public final class MultiSelectSetting extends Setting<List<String>> {
 private final List<String> options;
 public MultiSelectSetting(String name,String description,List<String> value,List<String> options){this(name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", ""),name,description,value,options);}
 public MultiSelectSetting(String id,String name,String description,List<String> value,List<String> options){super(id,name,description,List.copyOf(value));this.options=validateOptions(options);setValue(value);}
 private static List<String> validateOptions(List<String> values){Objects.requireNonNull(values,"options");LinkedHashSet<String> unique=new LinkedHashSet<>();for(String v:values){Objects.requireNonNull(v,"option");if(!unique.add(v))throw new IllegalArgumentException("Duplicate option: "+v);}if(unique.isEmpty())throw new IllegalArgumentException("options must not be empty");return List.copyOf(unique);}
 @Override protected List<String> validate(List<String> candidate){Objects.requireNonNull(candidate,"value");Set<String> seen=new LinkedHashSet<>();for(String v:candidate){if(!options.contains(v))throw new IllegalArgumentException("Unknown option: "+v);if(!seen.add(v))throw new IllegalArgumentException("Duplicate selected option: "+v);}return List.copyOf(seen);}
 @Override protected JsonElement encode(List<String> value){JsonArray a=new JsonArray();value.forEach(a::add);return a;}
 @Override protected List<String> decode(JsonElement json){if(!json.isJsonArray())throw new IllegalArgumentException("Expected JSON array");List<String> v=new ArrayList<>();for(JsonElement e:json.getAsJsonArray()){if(!e.isJsonPrimitive()||!e.getAsJsonPrimitive().isString())throw new IllegalArgumentException("Expected string in selection array");v.add(e.getAsString());}return validate(v);}
 public List<String> getOptions(){return options;}
}
