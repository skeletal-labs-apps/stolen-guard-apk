# Brand, onboarding, and device support

Stolen Guard is made by **Skeletal Labs Limited**. Its shield, ink background, warm gold details, and restrained motion establish a consistent identity without delaying access during an emergency.

The first-run pages teach three ideas before asking for permissions: the app waits quietly, the recovery command works through SMS, and setup has a small number of explicit steps. Users may skip the explanation, but Android permissions are still requested only when entering the operational dashboard.

Android layouts use density-independent dimensions and scalable text. Compact and tablet resource variants adjust gutters, illustration size, and headlines. Content scrolls on short screens and is width-limited on large screens.

“Works across Android” means verified behavior on the documented supported matrix, not every device ever produced. The current engineering floor is Android 8.0. Older versions are outside the support promise until a separate compatibility implementation and device test programme exists.
# If battery optimization is greyed out

Stolen Guard first asks Android whether its standard battery exemption is already active. When it is active, the setting may be greyed out because there is nothing left to switch on.

On Samsung, also open **Battery › Background usage limits › Never auto sleeping apps** and add Stolen Guard. Then review **Google › All services › Find Hub › Find your offline devices** and choose the strongest network option you are comfortable using. Android requires the owner to make these protected choices.
