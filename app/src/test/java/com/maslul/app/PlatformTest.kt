package com.maslul.app

import com.maslul.app.data.StopCall
import com.maslul.app.data.TransitousApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlatformTest {
    @Test
    fun readsPlatformFromStopDescription() {
        // stop_desc values as the GTFS gives them, from central stations around the country.
        assertEquals("13", TransitousApi.platformOf("רחוב: יהושע חנקין עיר: באר שבע רציף: 13  קומה:"))
        assertEquals("7", TransitousApi.platformOf("רחוב:   עיר: באר שבע רציף: 7   קומה:"))
        assertEquals("3א", TransitousApi.platformOf("רחוב: הגדוד העברי עיר: תל אביב יפו רציף: 3א קומה: 6"))
        assertEquals("24", TransitousApi.platformOf("רחוב: יפו עיר: ירושלים רציף: 24  קומה: 3"))
        assertEquals("5", TransitousApi.platformOf("רחוב: דרך חיל הים עיר: חיפה רציף: 5  קומה:"))
        assertEquals("2", TransitousApi.platformOf("רחוב: התמרים עיר: אילת רציף: 2  קומה:"))
        assertEquals("11", TransitousApi.platformOf("רחוב: הבנים עיר: עפולה רציף: 11  קומה:"))
    }

    @Test
    fun noPlatformWhenEmpty() {
        assertNull(TransitousApi.platformOf("רחוב: יצחק בן צבי 2 עיר: באר שבע רציף:  קומה:"))
        assertNull(TransitousApi.platformOf("רחוב: יצחק בן צבי 2 עיר: באר שבע רציף:"))
        assertNull(TransitousApi.platformOf("רחוב: הגעתון עיר: נהריה רציף:  קומה:"))
        assertNull(TransitousApi.platformOf(null))
    }

    @Test
    fun readsFloorButNotGroundLevel() {
        assertEquals("6", TransitousApi.floorOf("רחוב: הגדוד העברי עיר: תל אביב יפו רציף: 3 קומה: 6"))
        assertNull(TransitousApi.floorOf("רחוב: הרצל עיר: חולון רציף: 2 קומה: 0"))
        assertEquals("3", TransitousApi.floorOf("רחוב: יפו עיר: ירושלים רציף: 24  קומה: 3"))
        assertNull(TransitousApi.floorOf("רחוב: יהושע חנקין עיר: באר שבע רציף: 13  קומה:"))
    }

    @Test
    fun label() {
        fun stop(track: String?, floor: String?) = StopCall("s", "n", null, 0.0, 0.0, null, null, track, floor)
        assertEquals("Platform 13", stop("13", null).platformLabel)
        assertEquals("Platform 3, floor 6", stop("3", "6").platformLabel)
        assertEquals("Floor 6", stop(null, "6").platformLabel)
        assertNull(stop(null, null).platformLabel)
    }
}
