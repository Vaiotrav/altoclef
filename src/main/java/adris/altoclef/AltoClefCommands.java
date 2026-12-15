package adris.altoclef;

import adris.altoclef.commands.CoordsCommand;
import adris.altoclef.commands.DepositCommand;
import adris.altoclef.commands.DepotCommand;
import adris.altoclef.commands.WorldCommand;
import adris.altoclef.commands.ProjectCommand;
import adris.altoclef.commands.ProjectsCommand;
import adris.altoclef.commands.GenCommand;
import adris.altoclef.commands.SchemCommand;
import adris.altoclef.commands.EquipCommand;
import adris.altoclef.commands.FollowCommand;
import adris.altoclef.commands.FoodCommand;
import adris.altoclef.commands.GamerCommand;
import adris.altoclef.commands.GetCommand;
import adris.altoclef.commands.GiveCommand;
import adris.altoclef.commands.GotoCommand;
import adris.altoclef.commands.HelpCommand;
import adris.altoclef.commands.HeroCommand;
import adris.altoclef.commands.IdleCommand;
import adris.altoclef.commands.InventoryCommand;
import adris.altoclef.commands.ListCommand;
import adris.altoclef.commands.LocateStructureCommand;
import adris.altoclef.commands.MarvionCommand;
import adris.altoclef.commands.MeatCommand;
import adris.altoclef.commands.PauseCommand;
import adris.altoclef.commands.PortalCommand;
import adris.altoclef.commands.ReloadSettingsCommand;
import adris.altoclef.commands.SetGammaCommand;
import adris.altoclef.commands.StashCommand;
import adris.altoclef.commands.StatusCommand;
import adris.altoclef.commands.StopCommand;
import adris.altoclef.commands.TestCommand;
import adris.altoclef.commands.UnPauseCommand;
import adris.altoclef.commands.ResumeCommand;
import adris.altoclef.commands.ArmorCommand;
import adris.altoclef.commands.HuntCommand;
import adris.altoclef.commands.QueueCommand;
import adris.altoclef.commands.FarmCommand;
import adris.altoclef.commands.FurnacesCommand;
import adris.altoclef.commands.SmeltCommand;
import adris.altoclef.commands.random.DummyTaskCommand;
import adris.altoclef.commands.random.ScanCommand;
import adris.altoclef.commandsystem.exception.CommandException;

public class AltoClefCommands {
   public static void init() throws CommandException {
      AltoClef.getCommandExecutor()
         .registerNewCommand(
            new HelpCommand(),
            new GetCommand(),
            new ListCommand(),
            new EquipCommand(),
            new DepositCommand(),
            new StashCommand(),
            new GotoCommand(),
            new IdleCommand(),
            new HeroCommand(),
            new CoordsCommand(),
            new StatusCommand(),
            new InventoryCommand(),
            new LocateStructureCommand(),
            new StopCommand(),
            new PauseCommand(),
            new UnPauseCommand(),
            new ResumeCommand(),
            new SetGammaCommand(),
            new TestCommand(),
            new FoodCommand(),
            new MeatCommand(),
            new ReloadSettingsCommand(),
            new GamerCommand(),
            new MarvionCommand(),
            new DummyTaskCommand(),
            new FollowCommand(),
            new ScanCommand(),
            new GiveCommand(),
            new HuntCommand(),
            new QueueCommand(),
            new ArmorCommand(),
            new FurnacesCommand(),
            new SmeltCommand(),
            new FarmCommand(),
            new DepotCommand(),
            new SchemCommand(),
            new GenCommand(),
            new ProjectsCommand(),
            new ProjectCommand(),
            new WorldCommand(),
            new PortalCommand()
         );
   }
}
