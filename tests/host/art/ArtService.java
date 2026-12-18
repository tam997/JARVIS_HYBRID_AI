package vn.jarvis.app;

import java.util.Arrays;
import java.nio.charset.StandardCharsets;
import java.util.stream.IntStream;

// Exercise the exact JNI entry points used by the Android worker.
public class ArtService {
    private native byte[] render(String[] files,byte[] prompt,byte[] input,int side,int steps,float strength,int threads);
    public static void main(String[] args) {
        System.loadLibrary("jarvisart");
        ArtService art = new ArtService();
        byte[] rgb = null;
        for (String text : new String[]{"a red apple on a table", "a green apple, watercolor"}) {
            byte[] out = art.render(args,text.getBytes(StandardCharsets.UTF_8),rgb,256,3,.7f,3);
            if (out==null || out.length!=256*256*3 || Arrays.equals(rgb,out) ||
                IntStream.range(0,out.length).allMatch(i -> out[i]==out[0])) throw new AssertionError();
            System.out.println("OK " + (rgb==null?"text2img":"img2img"));
            rgb=out;
        }
    }
}
