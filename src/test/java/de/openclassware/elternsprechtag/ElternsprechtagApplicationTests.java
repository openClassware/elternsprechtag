package de.openclassware.elternsprechtag;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

// Against the test database, not against the development database: this test starts the real
// context and has the full migration chain run in doing so.
//
// It is the only test that sees the entire wiring — all views, presenters, use cases and adapters
// in one context. That is exactly why it stands here: a bean that cannot be resolved only in the
// interplay shows up in no slice test but only here.
@SpringBootTest
@ActiveProfiles("test")
class ElternsprechtagApplicationTests {

	@Test
	void contextLoads() {
	}

}
