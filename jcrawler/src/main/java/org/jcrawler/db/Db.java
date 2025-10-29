package org.jcrawler.db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class Db{
    public Connection con;//con holds the connection to the db
    public Db(){
        try{
            String jdbcUrl= "jdbc:sqlite:jcrawler.db";
            con= DriverManager.getConnection(jdbcUrl);
        }catch (SQLException e){
            System.err.println(e.getMessage());
        }
    }
}