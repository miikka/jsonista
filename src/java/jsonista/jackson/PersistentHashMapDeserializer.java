package jsonista.jackson;

import clojure.lang.ITransientMap;
import clojure.lang.PersistentArrayMap;
import clojure.lang.PersistentHashMap;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.deser.ContextualDeserializer;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;

import java.io.IOException;
import java.util.Arrays;
import java.util.Map;

public class PersistentHashMapDeserializer extends StdDeserializer<Map<String, Object>> implements ContextualDeserializer {

  private static boolean uniqueStringKeys(Object[] result, int size) {
    int limit = size << 1;
    for (int i = 0; i < limit; i += 2) {
      String key = (String) result[i];
      for (int j = i + 2; j < limit; j += 2) {
        if (key.equals(result[j])) {
          return false;
        }
      }
    }
    return true;
  }

  private static boolean addSeenKey(String[] seenKeys, String key) {
    int mask = seenKeys.length - 1;
    int index = key.hashCode() & mask;
    while (true) {
      String seen = seenKeys[index];
      if (seen == null) {
        seenKeys[index] = key;
        return true;
      }
      if (seen.equals(key)) {
        return false;
      }
      index = (index + 1) & mask;
    }
  }

  private KeyDeserializer _keyDeserializer;
  private JsonDeserializer<?> _valueDeserializer;
  private boolean _stringKeys;

  public PersistentHashMapDeserializer() {
    super(Map.class);
  }

  public PersistentHashMapDeserializer(KeyDeserializer keyDeser, JsonDeserializer<?> valueDeser) {
    this();
    _keyDeserializer = keyDeser;
    _valueDeserializer = valueDeser;
    _stringKeys = keyDeser != null && "com.fasterxml.jackson.databind.deser.std.StdKeyDeserializer$StringKD".equals(keyDeser.getClass().getName());
  }

  protected PersistentHashMapDeserializer withResolved(KeyDeserializer keyDeser, JsonDeserializer<?> valueDeser) {
    return this._keyDeserializer == keyDeser && this._valueDeserializer == valueDeser ? this : new PersistentHashMapDeserializer(keyDeser, valueDeser);
  }

  @Override
  public JsonDeserializer<Map<String, Object>> createContextual(DeserializationContext ctxt, BeanProperty beanProperty) throws JsonMappingException {
    JavaType object = ctxt.constructType(Object.class);
    KeyDeserializer keyDeser = ctxt.findKeyDeserializer(object, null);
    JsonDeserializer<Object> valueDeser = ctxt.findNonContextualValueDeserializer(object);
    return this.withResolved(keyDeser, valueDeser);
  }

  @Override
  @SuppressWarnings("unchecked")
  public Map<String, Object> deserialize(JsonParser p, DeserializationContext ctxt) throws IOException, JsonProcessingException {
    Object[] entries = new Object[32];
    int size = 0;
    boolean hasDuplicateStringKeys = false;
    String[] seenKeys = null;
    String fieldName;
    while ((fieldName = p.nextFieldName()) != null) {
      Object key = _stringKeys ? fieldName : _keyDeserializer.deserializeKey(fieldName, ctxt);
      p.nextToken();
      Object value = _valueDeserializer.deserialize(p, ctxt);
      if (size < 16) {
        int i = size << 1;
        entries[i] = key;
        entries[i + 1] = value;
        size++;
        if (_stringKeys && !hasDuplicateStringKeys) {
          if (seenKeys == null) {
            if (size == 9) {
              seenKeys = new String[32];
              for (int j = 0; j < i; j += 2) {
                if (!addSeenKey(seenKeys, (String) entries[j])) {
                  hasDuplicateStringKeys = true;
                }
              }
              if (!hasDuplicateStringKeys) {
                hasDuplicateStringKeys = !addSeenKey(seenKeys, fieldName);
              }
            }
          } else if (!addSeenKey(seenKeys, fieldName)) {
            hasDuplicateStringKeys = true;
          }
        }
      } else {
        ITransientMap t = PersistentHashMap.EMPTY.asTransient();
        for (int i = 0; i < size << 1; i += 2) {
          t = t.assoc(entries[i], entries[i + 1]);
        }
        t = t.assoc(key, value);
        while ((fieldName = p.nextFieldName()) != null) {
          Object nextKey = _stringKeys ? fieldName : _keyDeserializer.deserializeKey(fieldName, ctxt);
          p.nextToken();
          Object nextValue = _valueDeserializer.deserialize(p, ctxt);
          t = t.assoc(nextKey, nextValue);
        }
        return (Map<String, Object>) t.persistent();
      }
    }

    Object[] result = Arrays.copyOf(entries, size << 1);
    if (_stringKeys) {
      switch (size) {
        case 0:
        case 1:
          return (Map<String, Object>) new PersistentArrayMap(result);
        case 2:
          if (!((String) result[0]).equals(result[2])) {
            return (Map<String, Object>) new PersistentArrayMap(result);
          }
          break;
        case 3:
          if (!((String) result[0]).equals(result[2])
              && !((String) result[0]).equals(result[4])
              && !((String) result[2]).equals(result[4])) {
            return (Map<String, Object>) new PersistentArrayMap(result);
          }
          break;
        case 4:
          if (!((String) result[0]).equals(result[2])
              && !((String) result[0]).equals(result[4])
              && !((String) result[0]).equals(result[6])
              && !((String) result[2]).equals(result[4])
              && !((String) result[2]).equals(result[6])
              && !((String) result[4]).equals(result[6])) {
            return (Map<String, Object>) new PersistentArrayMap(result);
          }
          break;
        case 5:
          if (!((String) result[0]).equals(result[2])
              && !((String) result[0]).equals(result[4])
              && !((String) result[0]).equals(result[6])
              && !((String) result[0]).equals(result[8])
              && !((String) result[2]).equals(result[4])
              && !((String) result[2]).equals(result[6])
              && !((String) result[2]).equals(result[8])
              && !((String) result[4]).equals(result[6])
              && !((String) result[4]).equals(result[8])
              && !((String) result[6]).equals(result[8])) {
            return (Map<String, Object>) new PersistentArrayMap(result);
          }
          break;
        case 6:
          if (!((String) result[0]).equals(result[2])
              && !((String) result[0]).equals(result[4])
              && !((String) result[0]).equals(result[6])
              && !((String) result[0]).equals(result[8])
              && !((String) result[0]).equals(result[10])
              && !((String) result[2]).equals(result[4])
              && !((String) result[2]).equals(result[6])
              && !((String) result[2]).equals(result[8])
              && !((String) result[2]).equals(result[10])
              && !((String) result[4]).equals(result[6])
              && !((String) result[4]).equals(result[8])
              && !((String) result[4]).equals(result[10])
              && !((String) result[6]).equals(result[8])
              && !((String) result[6]).equals(result[10])
              && !((String) result[8]).equals(result[10])) {
            return (Map<String, Object>) new PersistentArrayMap(result);
          }
          break;
        case 7:
          if (!((String) result[0]).equals(result[2])
              && !((String) result[0]).equals(result[4])
              && !((String) result[0]).equals(result[6])
              && !((String) result[0]).equals(result[8])
              && !((String) result[0]).equals(result[10])
              && !((String) result[0]).equals(result[12])
              && !((String) result[2]).equals(result[4])
              && !((String) result[2]).equals(result[6])
              && !((String) result[2]).equals(result[8])
              && !((String) result[2]).equals(result[10])
              && !((String) result[2]).equals(result[12])
              && !((String) result[4]).equals(result[6])
              && !((String) result[4]).equals(result[8])
              && !((String) result[4]).equals(result[10])
              && !((String) result[4]).equals(result[12])
              && !((String) result[6]).equals(result[8])
              && !((String) result[6]).equals(result[10])
              && !((String) result[6]).equals(result[12])
              && !((String) result[8]).equals(result[10])
              && !((String) result[8]).equals(result[12])
              && !((String) result[10]).equals(result[12])) {
            return (Map<String, Object>) new PersistentArrayMap(result);
          }
          break;
        case 8:
          if (uniqueStringKeys(result, size)) {
            return (Map<String, Object>) new PersistentArrayMap(result);
          }
          break;
        default:
          if (!hasDuplicateStringKeys) {
            return (Map<String, Object>) new PersistentArrayMap(result);
          }
      }
    }
    return (Map<String, Object>) PersistentArrayMap.createAsIfByAssoc(result);
  }
}
