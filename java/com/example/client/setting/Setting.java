package com.example.client.setting;
import com.google.gson.JsonElement;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BooleanSupplier;
public abstract class Setting<T> {
    private final String id, name, description; private final T defaultValue; private T value;
    private BooleanSupplier availability = () -> true;
    protected Setting(String name, String description, T defaultValue) { this(slug(name), name, description, defaultValue); }
    protected Setting(String id, String name, String description, T defaultValue) {
        this.id = requireText(id, "id"); this.name = requireText(name, "name");
        this.description = Objects.requireNonNull(description, "description");
        this.defaultValue = Objects.requireNonNull(defaultValue, "defaultValue"); this.value = defaultValue;
    }
    private static String requireText(String value, String field) { Objects.requireNonNull(value, field); if (value.isBlank()) throw new IllegalArgumentException(field + " must not be blank"); return value; }
    private static String slug(String name) { Objects.requireNonNull(name, "name"); String id=name.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", ""); return id.isEmpty()?"setting":id; }
    protected abstract T validate(T candidate); protected abstract JsonElement encode(T value); protected abstract T decode(JsonElement json);
    public final String getId(){return id;} public final String getName(){return name;} public final String getDescription(){return description;}
    public final T getDefaultValue(){return defaultValue;} public final T getValue(){return value;}
    public final void setValue(T value){this.value=validate(Objects.requireNonNull(value,"value"));} public final void reset(){value=defaultValue;}
    public final boolean isAvailable(){return availability.getAsBoolean();} public final void setAvailability(BooleanSupplier availability){this.availability=Objects.requireNonNull(availability,"availability");}
    public final JsonElement serialize(){return encode(value);} public final JsonElement serializeDefault(){return encode(defaultValue);} public final void deserialize(JsonElement json){setValue(decode(Objects.requireNonNull(json,"json")));}
}
