package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;

/**
 * The calls about a room's video screen, as 05-architecture.md names them. The JSON is
 * written out here, so that "screen" is sent as true or false and not as a text.
 */
public abstract class ScreenApi extends RoomBookingApi {

    protected Reply send(MockHttpSession by, String path, String json) throws Exception {
        var request = post(path).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json)
                .secure(true).session(by);
        var response = api.perform(request).andReturn().getResponse();
        return new Reply(response.getStatus(), response.getContentAsString(),
                response.getHeader("Cache-Control"));
    }

    protected Reply addRoom(MockHttpSession by, String name, boolean screen) throws Exception {
        return send(by, "/api/rooms", "{\"name\":\"" + name + "\",\"size\":6,\"screen\":" + screen + "}");
    }

    protected Reply setScreen(MockHttpSession by, long room, boolean screen) throws Exception {
        return send(by, "/api/rooms/" + room + "/screen", "{\"screen\":" + screen + "}");
    }

    /** A new room that the manager has given a screen. */
    protected Room roomWithScreen() throws Exception {
        Room room = room();
        Reply set = setScreen(manager(), room.id(), true);
        assertThat(set.status()).as("give the room a screen: %s", set.body()).isEqualTo(200);
        return room;
    }

    /** The room as Manage rooms gets it, or null when it isn't listed. */
    protected Map<String, Object> managedRoom(String name) throws Exception {
        Reply reply = read(manager(), "/api/rooms");
        assertThat(reply.status()).as("manage rooms: %s", reply.body()).isEqualTo(200);
        return objectsWith(reply.json(), "size").stream()
                .filter(room -> name.equals(room.get("name")))
                .findFirst().orElse(null);
    }
}
