import controller.AppController;
import view.JobApplyView;
import view.JobListView;

public class App {
    public static void main(String[] args) {
        new AppController(new JobListView(), new JobApplyView());
    }
}
