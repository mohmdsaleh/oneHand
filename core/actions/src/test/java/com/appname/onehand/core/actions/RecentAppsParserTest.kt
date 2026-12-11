package com.appname.onehand.core.actions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentAppsParserTest {
    private val dump = """
ACTIVITY MANAGER RECENT TASKS (dumpsys activity recents)
mRecentsUid=-1
Recent tasks:
* Recent #0: Task{9f1a2b #4021 type=standard A=10226:com.google.android.youtube U=0 visible=true mode=fullscreen translucent=false sz=1}
  userId=0 effectiveUid=u0a226 mCallingUid=u0a226
  affinity=com.google.android.youtube
  intent={act=android.intent.action.MAIN cat=[android.intent.category.LAUNCHER] flg=0x10200000 cmp=com.google.android.youtube/.HomeActivity}
  realActivity=com.google.android.youtube/.HomeActivity
* Recent #1: Task{77ab #4019 type=home A=10100:com.android.launcher U=0 visible=false mode=fullscreen translucent=false sz=1}
  realActivity=com.android.launcher/.Launcher
* Recent #2: Task{55cd #4010 type=standard A=10200:com.appname.onehand U=0 visible=false mode=fullscreen translucent=false sz=2}
  realActivity=com.appname.onehand/.MainActivity
* Recent #3: Task{33ef #3990 type=standard A=10185:org.telegram.messenger U=0 visible=false mode=fullscreen translucent=false sz=1}
  intent={cmp=org.telegram.messenger/org.telegram.ui.LaunchActivity}
""".trimIndent()

    @Test
    fun keepsRecentsOrderAndTaskIds() {
        val tasks = RecentApps.parseDumpsys(dump)
        assertEquals(
            listOf(
                RecentTask("com.google.android.youtube", 4021, visible = true),
                RecentTask("com.appname.onehand", 4010, visible = false),
                RecentTask("org.telegram.messenger", 3990, visible = false),
            ),
            tasks,
        )
    }

    @Test
    fun theTaskOnScreenIsTheVisibleOne() {
        val tasks = RecentApps.parseDumpsys(dump)
        assertEquals("com.google.android.youtube", tasks.first { it.visible }.packageName)
        assertEquals(1, tasks.count { it.visible })
    }

    @Test
    fun skipsTheHomeScreen() {
        assertTrue(RecentApps.parseDumpsys(dump).none { it.packageName == "com.android.launcher" })
    }

    @Test
    fun emptyOrUnknownOutputGivesNothing() {
        assertTrue(RecentApps.parseDumpsys("").isEmpty())
        assertTrue(RecentApps.parseDumpsys("Permission denied").isEmpty())
    }
}
