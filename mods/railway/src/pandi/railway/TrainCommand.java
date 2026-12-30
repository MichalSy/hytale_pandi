package pandi.railway;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.function.BiFunction;

final class TrainCommand extends AbstractPlayerCommand {
    private static final String HELP = """
            W beschleunigt. S bremst und fährt dann rückwärts.
            Zum Ausrollen W oder S loslassen.
            Beim Auffahren auf eine stehende Lore hält der Zug und kuppelt an.
            Zum Weiterfahren W oder S erneut drücken.
            A oder D an der Weiche halten, um abzubiegen.
            /zug start fährt automatisch, /zug stopp hält an.
            /zug zurück wechselt die Fahrtrichtung.
            Mit /zug links, /zug rechts oder /zug geradeaus wählst du den Weg an der nächsten Weiche.""";

    private final BiFunction<Ref<EntityStore>, String, String> control;

    TrainCommand(BiFunction<Ref<EntityStore>, String, String> control) {
        this("zug", "Steuere deinen Zug.", control);
        addSubCommand(new TrainCommand("hilfe", "Zeigt die Zugsteuerung.", control, "help"));
        addSubCommand(new TrainCommand("start", "Losfahren", control));
        addSubCommand(new TrainCommand("stopp", "Anhalten", control, "stop"));
        addSubCommand(new TrainCommand("zurueck", "Fahrtrichtung wechseln", control, "zurück"));
        addSubCommand(new TrainCommand("links", "An der nächsten Weiche links fahren", control));
        addSubCommand(new TrainCommand("rechts", "An der nächsten Weiche rechts fahren", control));
        addSubCommand(new TrainCommand("geradeaus", "An der nächsten Weiche geradeaus fahren", control));
    }

    private TrainCommand(String name, String description, BiFunction<Ref<EntityStore>, String, String> control,
                         String... aliases) {
        super(name, description);
        this.control = control;
        requireNoPermission();
        addAliases(aliases);
    }

    @Override
    protected void execute(CommandContext context, Store<EntityStore> store, Ref<EntityStore> rider,
                           PlayerRef player, World world) {
        String response = switch (getName()) {
            case "zug", "hilfe" -> HELP;
            default -> control.apply(rider, getName());
        };
        context.sendMessage(Message.raw(response));
    }
}
