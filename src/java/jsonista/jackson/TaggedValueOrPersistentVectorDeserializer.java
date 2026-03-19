package jsonista.jackson;

import clojure.lang.*;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public class TaggedValueOrPersistentVectorDeserializer extends StdDeserializer<Object> {

  private final Map<String, IFn> decoders;

  public TaggedValueOrPersistentVectorDeserializer(Map<String, IFn> decoders) {
    super(List.class);
    this.decoders = decoders;
  }

  @Override
  @SuppressWarnings("unchecked")
  public Object deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
    JsonDeserializer<Object> deser = ctxt.findNonContextualValueDeserializer(ctxt.constructType(Object.class));
    JsonToken token = p.nextToken();
    if (token == JsonToken.END_ARRAY) {
      return PersistentVector.EMPTY;
    }

    Object first = deser.deserialize(p, ctxt);
    if (token == JsonToken.VALUE_STRING) {
      IFn decode = decoders.get(first);
      if (decode != null) {
        /* Jump to tagged value. */
        p.nextToken();
        Object o = decode.invoke(deser.deserialize(p, ctxt));
        /* Jump to end of list. */
        p.nextToken();
        return o;
      }
    }

    Object[] values = new Object[16];
    values[0] = first;
    int size = 1;
    while ((token = p.nextToken()) != JsonToken.END_ARRAY) {
      Object value = deser.deserialize(p, ctxt);
      if (size < values.length) {
        values[size++] = value;
      } else {
        ITransientCollection t = PersistentVector.EMPTY.asTransient();
        for (int i = 0; i < size; i++) {
          t = t.conj(values[i]);
        }
        t = t.conj(value);
        while ((token = p.nextToken()) != JsonToken.END_ARRAY) {
          t = t.conj(deser.deserialize(p, ctxt));
        }
        return t.persistent();
      }
    }
    return PersistentVector.create(Arrays.copyOf(values, size));
  }
}
