package studio.mojing.ink

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],qualifiers="w960dp-h672dp-land-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BookFoldTest{
    @Test fun unfolded()=StampTest().editor(true)
}
