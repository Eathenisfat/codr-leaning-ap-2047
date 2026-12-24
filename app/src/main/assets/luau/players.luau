------------------------------------------------------------------------------------------
-- Server and client. Codr runs both in one world, but scripts still know which side they're
-- on, remotes only work the right way round, and more players can join: ones that Codr plays.
------------------------------------------------------------------------------------------
;(function()
	-- "client", "server", or nil for code that isn't in a script of its own (a lesson's exercise).
	-- The second result is the player whose client it is.
	local function side()
		for level = 2, 40 do
			local f = debug.info(level, "f")
			if not f then
				return nil
			end
			local inst = rawget(getfenv(f), "script")
			local st = inst and kindOf[inst] == "Instance" and state[inst]
			if st and st.cls.name == "LocalScript" then
				return "client", st.owner or localPlayer
			elseif st and st.cls.name == "Script" then
				return "server"
			end
		end
		return nil
	end

	local run = classes.RunService.methods
	run.IsServer = function() return side() ~= "client" end
	run.IsClient = function() return side() == "client" end

	classes.Players.props.LocalPlayer.get = function()
		local where, who = side()
		if where == "server" then
			return nil
		end
		return who or localPlayer
	end

	-- Things that work here but wouldn't in Roblox, said once each
	local told = {}
	local function tell(text)
		if not told[text] then
			told[text] = true
			OUT(1, text)
		end
	end
	local clientOnly = { UserInputService = true, ContextActionService = true }
	local serverOnly = {
		ServerStorage = "A LocalScript can't see what's in ServerStorage. Use ReplicatedStorage for things both sides need.",
		ServerScriptService = "A LocalScript can't see what's in ServerScriptService.",
		DataStoreService = "Data stores only work on the server. In Roblox this LocalScript would get an error.",
		MemoryStoreService = "Memory stores only work on the server. In Roblox this LocalScript would get an error.",
		MessagingService = "MessagingService only works on the server. In Roblox this LocalScript would get an error.",
	}
	local getService = classes.DataModel.methods.GetService
	classes.DataModel.methods.GetService = function(self, name)
		if clientOnly[name] and side() == "server" then
			tell(name .. " only works in a LocalScript. In Roblox this Script would never hear anything.")
		elseif serverOnly[name] and side() == "client" then
			tell(serverOnly[name])
		end
		return getService(self, name)
	end

	-- Remotes -----------------------------------------------------------------------------------
	-- What arrives is a copy, the way it is after a trip over the internet: no functions, no metatables.
	local function wire(value, seen)
		if type(value) == "function" or type(value) == "thread" then
			return nil
		elseif type(value) == "table" and not kindOf[value] then
			seen = seen or {}
			if seen[value] then
				error("tables cannot be cyclic", 0)
			end
			seen[value] = true
			local copy = {}
			local names, places = false, false
			for k, v in next, value do
				if type(k) == "number" then
					places = true
				else
					names = true
					k = tostring(k)
				end
				copy[k] = wire(v, seen)
			end
			if names and places then
				for k in copy do
					if type(k) == "string" then
						copy[k] = nil
					end
				end
				tell("A table sent through a remote had both a list and names in it. Only the list arrives, like in Roblox.")
			end
			seen[value] = nil
			return copy
		end
		return value
	end
	local function send(...)
		local list = table.pack(...)
		for i = 1, list.n do
			list[i] = wire(list[i])
		end
		return table.unpack(list, 1, list.n)
	end

	local bots = {} -- player -> what Codr knows about them
	local function needPlayer(name, player)
		if not (kindOf[player] == "Instance" and state[player].cls.name == "Player") then
			error(name .. ": player argument must be a Player object", 3)
		end
	end
	local function received(player, remote, ...)
		local bot = bots[player]
		if bot then
			table.insert(bot.received, { remote = remote.Name, ... })
		end
	end

	local re = classes.RemoteEvent.methods
	re.FireServer = function(self, ...)
		local where, who = side()
		if where == "server" then
			error("FireServer can only be called from the client", 2)
		end
		fireIf(state[self], "OnServerEvent", who or localPlayer, send(...))
	end
	re.FireClient = function(self, player, ...)
		if side() == "client" then
			error("FireClient can only be called from the server", 2)
		end
		needPlayer("FireClient", player)
		if player == localPlayer then
			fireIf(state[self], "OnClientEvent", send(...))
		else
			received(player, self, send(...))
		end
	end
	re.FireAllClients = function(self, ...)
		if side() == "client" then
			error("FireAllClients can only be called from the server", 2)
		end
		fireIf(state[self], "OnClientEvent", send(...))
		for player in bots do
			received(player, self, send(...))
		end
	end
	for name in re do
		classes.UnreliableRemoteEvent.methods[name] = re[name]
	end
	local rf = classes.RemoteFunction.methods
	rf.InvokeServer = function(self, ...)
		local where, who = side()
		if where == "server" then
			error("InvokeServer can only be called from the client", 2)
		end
		local started = CLOCK()
		while not state[self].props.OnServerInvoke do -- Roblox waits too
			if CLOCK() - started > 5 then
				error("Nothing has set OnServerInvoke on " .. fullName(self), 2)
			end
			task.wait()
		end
		return send(state[self].props.OnServerInvoke(who or localPlayer, send(...)))
	end
	rf.InvokeClient = function(self, player, ...)
		if side() == "client" then
			error("InvokeClient can only be called from the server", 2)
		end
		needPlayer("InvokeClient", player)
		if player ~= localPlayer then
			received(player, self, send(...))
			return nil
		end
		local cb = state[self].props.OnClientInvoke
		if not cb then
			error("RemoteFunction has no OnClientInvoke callback", 2)
		end
		return send(cb(send(...)))
	end

	-- More players ------------------------------------------------------------------------------
	local everyone = classes.Players.methods
	everyone.GetPlayers = function()
		local list = {}
		for _, c in state[players].children do
			if state[c].cls.name == "Player" then
				table.insert(list, c)
			end
		end
		return list
	end
	everyone.GetPlayerFromCharacter = function(self, model)
		if model ~= nil then
			for _, p in everyone.GetPlayers() do
				if state[p].props.Character == model then
					return p
				end
			end
		end
		return nil
	end
	everyone.GetPlayerByUserId = function(self, id)
		for _, p in everyone.GetPlayers() do
			if p.UserId == id then
				return p
			end
		end
		return nil
	end
	classes.Player.props.UserId.get = function(_, st)
		return st.userId or 1
	end

	local leave
	local function spawnBot(player)
		local pst = state[player]
		local old = pst.props.Character
		if old then
			fireIf(pst, "CharacterRemoving", old)
			old:Destroy()
		end
		local x, y, z = spawnPoint(player)
		local model = players:CreateHumanoidModelFromDescription()
		model.Name = pst.Name
		model:PivotTo(cf(x + 4 * bots[player].number, y, z))
		pst.props.Character = model
		local humanoid = model:FindFirstChildOfClass("Humanoid")
		humanoid.Died:Connect(function()
			task.delay(players.RespawnTime, function()
				if bots[player] and players.CharacterAutoLoads and pst.props.Character == model then
					spawnBot(player)
				end
			end)
		end)
		setParent(model, workspaceProxy)
		propChanged(player, pst, "Character")
		fireIf(pst, "CharacterAdded", model)
	end
	local loadMine = loadCharacter
	loadCharacter = function(player)
		if bots[player] then
			return spawnBot(player)
		end
		return loadMine(player)
	end
	local function kick(self, message)
		if bots[self] then
			OUT(3, state[self].Name .. " was kicked" .. (if message then ": " .. tostring(message) else ""))
			leave(self)
		else
			warn("You were kicked" .. (if message then ": " .. tostring(message) else ""))
		end
	end
	classes.Player.methods.Kick = kick

	local count = 0
	local function join(name)
		if not IS_PLAY then
			error("Other players can only join in Play", 2)
		end
		count += 1
		local player, pst = newInstance("Player")
		pst.Name = name or ("Player" .. count + 1)
		pst.userId = 1 + count
		bots[player] = { number = count, received = {} }
		for _, class in { "PlayerGui", "PlayerScripts", "Backpack", "StarterGear" } do
			local folder, st = newInstance(class)
			st.Name = class
			setParent(folder, player)
		end
		setParent(player, players)
		OUT(3, pst.Name .. " joined")
		fireIf(state[players], "PlayerAdded", player)
		if players.CharacterAutoLoads then
			spawnBot(player)
		end
		return player
	end
	leave = function(player)
		if not bots[player] then
			return
		end
		fireIf(state[players], "PlayerRemoving", player)
		bots[player] = nil
		local pst = state[player]
		if pst.props.Character then
			fireIf(pst, "CharacterRemoving", pst.props.Character)
			pst.props.Character:Destroy()
		end
		player:Destroy()
	end
	local function walk(player, spot)
		local model = state[player].props.Character
		local humanoid = model and model:FindFirstChildOfClass("Humanoid")
		if humanoid then
			humanoid:MoveTo(spot)
		end
	end
	local function fire(player, remote, ...)
		if state[remote].cls.name == "RemoteFunction" then
			local answer = state[remote].props.OnServerInvoke
			return answer and send(answer(player, send(...)))
		end
		fireIf(state[remote], "OnServerEvent", player, send(...))
		return nil
	end
	-- for the checks behind lessons' exercises
	__test = table.freeze({
		me = function() return localPlayer end,
		gui = function(name)
			return localPlayer:FindFirstChildOfClass("PlayerGui"):FindFirstChild(name, true)
		end,
		press = function(button)
			hooks.event.g(guiId(button) .. " click")
			task.wait(0.05)
		end,
		key = function(name, down)
			hooks.event.key(name .. (if down then " 1" else " 0"))
			task.wait(0.05)
		end,
		join = join,
		leave = leave,
		walk = walk,
		fire = fire,
		received = function(player)
			return bots[player] and bots[player].received
		end,
	})

	-- A LocalScript with the attribute Exploiter = "name" belongs to somebody else
	hooks.othersScript = function(inst)
		return state[inst].cls.name == "LocalScript" and not state[inst].owner and inst:GetAttribute("Exploiter") ~= nil
	end
	hooks.firstSpawn = hooks.firstSpawn or {}
	table.insert(hooks.firstSpawn, function()
		local sps = services.StarterPlayer:FindFirstChild("StarterPlayerScripts")
		for _, s in sps and sps:GetDescendants() or {} do
			local name = state[s].cls.name == "LocalScript" and s:GetAttribute("Exploiter")
			if name then
				task.delay(0.5, function()
					local player = join(name)
					local copy = s:Clone()
					state[copy].owner = player
					setParent(copy, player:FindFirstChild("PlayerScripts"))
					startScript(copy)
				end)
			end
		end
	end)

	-- What the app's Players sheet sends: join, leave, near, away, die, fire
	local function find(name)
		for player in bots do
			if state[player].Name == name then
				return player
			end
		end
		return nil
	end
	hooks.event.bot = function(text)
		local what, name, rest = string.match(text, "^(%S+)\t([^\t]*)\t?(.*)$")
		if what == "join" then
			if not find(name) then
				join(name)
			end
			return
		end
		local player = find(name)
		if not player then
			return
		end
		local mine = localPlayer.Character and localPlayer.Character.PrimaryPart
		local model = state[player].props.Character
		if what == "leave" then
			leave(player)
		elseif what == "near" and mine then
			walk(player, mine.Position)
		elseif what == "away" and model and model.PrimaryPart then
			walk(player, model.PrimaryPart.Position + v3(math.random(-40, 40), 0, math.random(-40, 40)))
		elseif what == "die" and model then
			model:FindFirstChildOfClass("Humanoid").Health = 0
		elseif what == "chat" then
			hooks.chat(player, rest)
		elseif what == "fire" then
			-- the remote's full name, then what to send, written the way it would be in a script
			local path, args = string.match(rest, "^([^\t]*)\t?(.*)$")
			for _, d in game:GetDescendants() do
				local class = state[d].cls.name
				if (class == "RemoteEvent" or class == "UnreliableRemoteEvent" or class == "RemoteFunction") and fullName(d) == path then
					local values, err = COMPILE("return " .. args, "Message", setmetatable({ player = player }, { __index = GLOBALS }))
					if not values then
						OUT(2, tostring(err))
						return
					end
					OUT(3, `{name} sends {d.Name}({args})`)
					local got = table.pack(fire(player, d, values()))
					if class == "RemoteFunction" then
						OUT(3, "The server answered:")
						print(table.unpack(got, 1, got.n))
					end
					return
				end
			end
		end
	end

	-- Lessons can hold several scripts: { class, place, name, source } ----------------------------
	for _, s in __scripts or {} do
		local class, place, name, source = table.unpack(s)
		local where = place == "workspace" and workspaceProxy or services[place]
		if place == "StarterPlayerScripts" or place == "StarterCharacterScripts" then
			where = services.StarterPlayer:FindFirstChild(place)
			if not where then
				where = newInstance(place)
				state[where].Name = place
				setParent(where, services.StarterPlayer)
			end
		end
		where = where or game:GetService(place)
		local inst, st = newInstance(class == "Exploiter" and "LocalScript" or class)
		st.Name = name ~= "" and name or class
		st.source = source
		if class == "Exploiter" then
			inst:SetAttribute("Exploiter", name ~= "" and name or "Guest")
		end
		setParent(inst, where)
	end
end)()
