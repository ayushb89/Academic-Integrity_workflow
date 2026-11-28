package edu.srmist.academicintegrity;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@Disabled("Starts the full app, which needs a reachable Camunda cluster; run manually when the cluster is up.")
class AcademicintegrityApplicationTests {

	@Test
	void contextLoads() {
	}

}
