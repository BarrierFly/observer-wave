package peoplecanfly.observerwave.config;

import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;
import java.io.IOException;

/** Reads and writes time units by their lowercase id, accepting any case on input. */
public final class TimeUnitAdapter extends TypeAdapter<TimeUnit> {

    @Override
    public void write(JsonWriter out, TimeUnit value) throws IOException {
        out.value((value == null ? TimeUnit.QUEUE : value).id());
    }

    @Override
    public TimeUnit read(JsonReader in) throws IOException {
        return TimeUnit.parse(in.nextString());
    }
}
