import java.io.File;
import java.nio.charset.StandardCharsets;
import vn.jarvis.core.Config;
import vn.jarvis.offlineengine.Local;
import vn.jarvis.offlineengine.PromptKt;
import kotlinx.coroutines.*;
import kotlin.Unit;

class Inference {
    public static void main(String[] args) throws Exception {
        System.loadLibrary("jarvis");
        File model = new File(args[0]);
        var local = new Local(model, new Config());
        var method = Local.class.getDeclaredMethod("run", String.class, byte[].class,
            int.class, int.class, float.class, float.class, Local.Sink.class);
        method.setAccessible(true);
        for (boolean cancel : new boolean[]{false,true}) {
            var text = new StringBuilder();
            CompletableJob job = JobKt.Job((Job)null);
            var sink = new Local.Sink(job, part -> {
                text.append(part);
                if (cancel && text.length() >= 3) job.cancel(null);
                return Unit.INSTANCE;
            });
            var query = PromptKt.localQuery("Chỉ trả lời bằng số. 2 + 2 = ?", "Bạn là Jarvis. Trả lời tiếng Việt ngắn gọn.",
                "", "", java.time.LocalDate.now());
            int n = (int) method.invoke(local, model.getAbsolutePath(),query.getBytes(StandardCharsets.UTF_8),
                1024,2,0f,.9f,sink);
            System.out.println("cancel=" + cancel + " n=" + n + " output=" + PromptKt.visibleAnswer(text.toString()));
            if (cancel ? job.isActive() : (n<=0 || !PromptKt.visibleAnswer(text.toString()).trim().matches("4[.]?"))) throw new AssertionError();
        }
    }
}
