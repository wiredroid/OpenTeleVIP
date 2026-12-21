package com.my.televip.backup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import com.my.televip.Database.DeletedMessageDatabase;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class DeletedMessagesBackupTest {

    @Test
    public void serializeValidateAndMergeCount() throws Exception {
        DeletedMessageDatabase.Record r1 = new DeletedMessageDatabase.Record(
                1001L, -2002L, 10, 0L, 1700000000, new byte[]{1, 2, 3}, "hello", 3, 1700000100L);
        DeletedMessageDatabase.Record r2 = new DeletedMessageDatabase.Record(
                1001L, -2002L, 11, 0L, 1700000010, null, "world", 5, 1700000200L);

        String json = DeletedMessagesBackup.serialize(Arrays.asList(r1, r2));
        List<DeletedMessageDatabase.Record> parsed = DeletedMessagesBackup.parseAndValidate(json);
        assertEquals(2, parsed.size());
        assertEquals("hello", parsed.get(0).textPreview);

        // Re-importing the exact same backup yields 0 new records
        assertEquals(0, DeletedMessagesBackup.countNewRecords(Arrays.asList(r1, r2), parsed));
        // Importing into partial set yields 1 new record
        assertEquals(1, DeletedMessagesBackup.countNewRecords(Collections.singletonList(r1), parsed));
    }

    @Test
    public void rejectsInvalidBackupJson() {
        try {
            DeletedMessagesBackup.parseAndValidate("{\"format\":\"wrong\"}");
            fail("Expected IllegalArgumentException");
        } catch (Exception expected) {
            // ok
        }
    }
}
